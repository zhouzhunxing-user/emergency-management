package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.common.approval.ApprovalCommand;
import com.jtzn.emergency.common.approval.ApprovalEngineService;
import com.jtzn.emergency.common.approval.ApprovalInstance;
import com.jtzn.emergency.common.approval.ApprovalPort;
import com.jtzn.emergency.common.approval.ApprovalStartCommand;
import com.jtzn.emergency.common.file.AttachmentSecurityPolicy;
import com.jtzn.emergency.common.file.FileStorageService;
import com.jtzn.emergency.common.notice.NoticeMessage;
import com.jtzn.emergency.common.notice.NoticeService;
import com.jtzn.emergency.common.template.CommonTemplateService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.AuthPrincipal;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.log.OperationLogRecorder;
import com.jtzn.emergency.system.service.OrgScopeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** 收发文登记、审批、传阅签收和归档闭环。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DutyDocumentService {
    /** 业务时区：统一按北京时间写入时间字段，不依赖数据库容器时区 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final BizScope bizScope;
    private final NamedParameterJdbcTemplate jdbc;
    private final OrgScopeService orgScopeService;
    private final NoticeService noticeService;
    private final CommonTemplateService templateService;
    private final FileStorageService fileStorageService;
    private final ApprovalPort approvalPort;

    @Autowired(required = false)
    private ApprovalEngineService approvalEngineService;

    @Autowired(required = false)
    private OperationLogRecorder operationLogRecorder;

    /** 值守通用附件单文件大小上限，默认 10MB，可由配置覆盖 */
    @org.springframework.beans.factory.annotation.Value("${emergency.file.duty-max-bytes:10485760}")
    private long maxAttachmentBytes;

    /** 收发文列表公共查询部分，列表与计数共用，避免两处口径漂移。 */
    private static final String DOC_SELECT = "SELECT d.document_id documentId,d.document_no documentNo,"
            + "d.document_type documentType,d.category,d.title,d.counterparty_unit counterpartyUnit,"
            + "d.counterparty_org_id counterpartyOrgId,d.source_document_id sourceDocumentId,"
            + "d.source_org_id sourceOrgId,d.doc_date docDate,"
            + "d.confidentiality,d.status,d.version,"
            + "d.approved_at approvedAt,d.archived_at archivedAt,d.retention_until retentionUntil,"
            + "d.create_by createBy,(SELECT u.nick_name FROM sys_user u WHERE u.user_id=d.create_by) createByName,"
            + "d.create_time createTime, "
            + "(SELECT COUNT(*) FROM emg_duty_document_recipient r WHERE r.document_id=d.document_id AND r.deleted=0) recipientCount, "
            + "(SELECT COUNT(*) FROM emg_duty_document_recipient r WHERE r.document_id=d.document_id AND r.deleted=0 AND r.received_at IS NOT NULL) receivedCount, "
            + "(SELECT COUNT(*) FROM emg_duty_document_org_dispatch o WHERE o.document_id=d.document_id AND o.deleted=0) orgDispatchCount, "
            + "(SELECT COUNT(*) FROM emg_duty_document_org_dispatch o WHERE o.document_id=d.document_id AND o.deleted=0 AND o.status='ACKNOWLEDGED') orgAckCount ";

    private static final String DOC_WHERE = " FROM emg_duty_document d WHERE d.deleted=0 AND d.org_id IN (:orgIds)"
            + " AND (:type IS NULL OR d.document_type=:type) AND (:status IS NULL OR d.status=:status)"
            + " AND (:keyword IS NULL OR d.document_no LIKE :keyword OR d.title LIKE :keyword OR d.content LIKE :keyword OR d.counterparty_unit LIKE :keyword)";

    private static final String ACK_CLAUSE = " AND ("
            + "(d.status='DISTRIBUTED' AND EXISTS ("
            + "SELECT 1 FROM emg_duty_document_recipient r2 WHERE r2.document_id=d.document_id"
            + " AND r2.user_id=:uid AND r2.received_at IS NULL AND r2.deleted=0))"
            + " OR EXISTS (SELECT 1 FROM emg_duty_document_org_dispatch o2 WHERE o2.target_document_id=d.document_id"
            + " AND o2.to_org_id=d.org_id AND o2.status='SENT' AND o2.deleted=0))";

    /**
     * 批量查询收发文当前状态，供交接单事项回显使用。
     *
     * @param ids 收发文ID集合
     * @return 收发文ID到状态的映射
     */
    public Map<Long, String> statusMap(java.util.Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> result = new java.util.HashMap<>();
        jdbc.query("SELECT document_id, status FROM emg_duty_document WHERE deleted=0 AND document_id IN (:ids)",
                new MapSqlParameterSource("ids", ids),
                rs -> {
                    result.put(rs.getLong(1), rs.getString(2));
                });
        return result;
    }

    public List<Map<String, Object>> list(String keyword, String type, String status, boolean ack, int page, int size) {
        AuthPrincipal p = principal();
        Set<Long> orgIds = p.includeChildren() ? orgScopeService.getOrgAndDescendantIds(p.orgId()) : java.util.Set.of(p.orgId());
        if (orgIds.isEmpty()) return List.of();
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 1);
        var params = filterParams(keyword, type, status, orgIds, p.userId())
                .addValue("offset", (safePage - 1) * safeSize)
                .addValue("limit", safeSize);
        return jdbc.queryForList(DOC_SELECT + DOC_WHERE + (ack ? ACK_CLAUSE : "")
                + " ORDER BY d.create_time DESC,d.document_id DESC LIMIT :offset,:limit", params);
    }

    /**
     * 收发文分页查询，返回总数以便前端翻页。
     *
     * @param keyword 文号/标题/正文关键词
     * @param type    收/发文
     * @param status  状态
     * @param ack     只看待我签收
     * @param page    页码，从 1 开始
     * @param size    每页条数，上限 100
     * @return 分页结果
     */
    public Map<String, Object> page(String keyword, String type, String status, boolean ack, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 1);
        List<Map<String, Object>> records = list(keyword, type, status, ack, safePage, safeSize);
        return Map.of("records", records, "total", count(keyword, type, status, ack),
                "page", safePage, "size", safeSize);
    }

    /** 与列表同条件的总数统计。 */
    private long count(String keyword, String type, String status, boolean ack) {
        AuthPrincipal p = principal();
        Set<Long> orgIds = p.includeChildren() ? orgScopeService.getOrgAndDescendantIds(p.orgId()) : java.util.Set.of(p.orgId());
        if (orgIds.isEmpty()) return 0;
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + DOC_WHERE + (ack ? ACK_CLAUSE : ""),
                filterParams(keyword, type, status, orgIds, p.userId()), Long.class);
        return total == null ? 0 : total;
    }

    private MapSqlParameterSource filterParams(String keyword, String type, String status,
                                              Set<Long> orgIds, Long userId) {
        return new MapSqlParameterSource().addValue("orgIds", orgIds)
                .addValue("keyword", contains(keyword)).addValue("type", blankToNull(type))
                .addValue("status", blankToNull(status)).addValue("uid", userId);
    }

    public Map<String, Object> detail(long id) {
        AuthPrincipal p = principal();
        Set<Long> orgIds = p.includeChildren() ? orgScopeService.getOrgAndDescendantIds(p.orgId()) : java.util.Set.of(p.orgId());
        var params = new MapSqlParameterSource().addValue("id", id).addValue("orgIds", orgIds);
        Map<String, Object> doc;
        try {
            doc = jdbc.queryForMap("SELECT d.document_id documentId,d.org_id orgId,d.document_no documentNo,d.document_type documentType,d.category,d.title,d.counterparty_unit counterpartyUnit,d.counterparty_org_id counterpartyOrgId,d.source_document_id sourceDocumentId,d.source_org_id sourceOrgId,d.doc_date docDate,d.content,d.confidentiality,d.status,d.version,d.approved_by approvedBy,d.approved_at approvedAt,d.archived_at archivedAt,d.retention_until retentionUntil,d.create_by createBy,(SELECT u.nick_name FROM sys_user u WHERE u.user_id=d.create_by) createByName,d.create_time createTime,d.update_time updateTime FROM emg_duty_document d WHERE d.document_id=:id AND d.org_id IN (:orgIds) AND d.deleted=0", params);
        } catch (org.springframework.dao.EmptyResultDataAccessException ex) {
            throw new ServiceException("收发文不存在或无权查看");
        }
        params.addValue("orgId", doc.get("orgId"));
        doc.put("recipients", jdbc.queryForList("SELECT recipient_id recipientId,user_id userId,user_name userName,received_at receivedAt,receipt_remark receiptRemark FROM emg_duty_document_recipient WHERE document_id=:id AND org_id=:orgId AND deleted=0 ORDER BY user_name", params));
        doc.put("attachments", jdbc.queryForList("SELECT attachment_id attachmentId,file_name fileName,file_size fileSize,content_type contentType,create_time createTime FROM emg_duty_document_attachment WHERE document_id=:id AND org_id=:orgId AND deleted=0 ORDER BY attachment_id", params));
        doc.put("versions", jdbc.queryForList("SELECT version_id versionId,version,status,title,change_name changeName,create_time createTime FROM emg_duty_document_version WHERE document_id=:id AND org_id=:orgId AND deleted=0 ORDER BY version_id DESC", params));
        doc.put("timeline", jdbc.queryForList("SELECT action,actor_name actorName,remark,from_status fromStatus,to_status toStatus,create_time createTime FROM emg_duty_document_log WHERE document_id=:id AND org_id=:orgId AND deleted=0 ORDER BY log_id", params));
        // 发文视角：跨机构下发清单与各机构签收进度
        List<Map<String, Object>> orgDispatches = jdbc.queryForList("SELECT dispatch_id dispatchId,to_org_id toOrgId,to_org_name toOrgName,target_document_id targetDocumentId,status,ack_by_name ackByName,ack_at ackAt,ack_remark ackRemark FROM emg_duty_document_org_dispatch WHERE document_id=:id AND deleted=0 ORDER BY dispatch_id", params);
        doc.put("orgDispatches", orgDispatches);
        // 详情抽屉标题用「已签收数/总数」：与列表口径一致，按跨机构下发清单回填
        doc.put("orgDispatchCount", orgDispatches.size());
        doc.put("orgAckCount", orgDispatches.stream()
                .filter(item -> "ACKNOWLEDGED".equals(item.get("status")))
                .count());
        // 收文视角：本收文对应的跨机构下发回执
        Object sourceDocumentId = doc.get("sourceDocumentId");
        if (sourceDocumentId instanceof Number) {
            List<Map<String, Object>> receipts = jdbc.queryForList(
                    "SELECT o.dispatch_id dispatchId,o.from_org_id fromOrgId,"
                            + "(SELECT so.org_name FROM sys_org so WHERE so.org_id=o.from_org_id) fromOrgName,"
                            + "o.status,o.ack_by_name ackByName,o.ack_at ackAt,o.ack_remark ackRemark "
                            + "FROM emg_duty_document_org_dispatch o WHERE o.target_document_id=:targetDocId AND o.deleted=0 LIMIT 1",
                    new MapSqlParameterSource().addValue("targetDocId", id));
            doc.put("crossOrgReceipt", receipts.isEmpty() ? null : receipts.get(0));
        } else {
            doc.put("crossOrgReceipt", null);
        }
        return doc;
    }

    /**
     * 系统内启用机构候选：除当前机构外，按排序号与机构ID升序，供收发文来文/主送单位与跨机构下发选择。
     *
     * @return 机构列表
     */
    public List<Map<String, Object>> orgOptions() {
        AuthPrincipal p = principal();
        return jdbc.queryForList(
                "SELECT org_id orgId,org_name orgName FROM sys_org WHERE deleted=0 AND status=1 AND org_id<>:orgId ORDER BY sort_order,org_id",
                new MapSqlParameterSource("orgId", p.orgId()));
    }

    public List<Map<String,Object>> candidates() {
        AuthPrincipal p = principal();
        if (p.includeChildren()) return List.of();
        // 只列出真正拥有收发文查看权（菜单权限 emg:duty:document:list）的启用人员，避免选到无权限的人后签收 403
        return jdbc.queryForList("SELECT DISTINCT u.user_id userId,u.nick_name nickName FROM sys_user u"
                + " JOIN sys_user_role ur ON ur.user_id=u.user_id"
                + " JOIN sys_role r ON r.role_id=ur.role_id AND r.deleted=0 AND r.status=1"
                + " JOIN sys_role_menu rm ON rm.role_id=r.role_id"
                + " JOIN sys_menu m ON m.menu_id=rm.menu_id AND m.deleted=0 AND m.perms='emg:duty:document:list'"
                + " WHERE u.org_id=:orgId AND u.status=1 AND u.deleted=0 ORDER BY u.nick_name",
                new MapSqlParameterSource("orgId", p.orgId()));
    }

    /**
     * 待当前用户审批的收发文数量。放开自审后本人登记的也计入。
     *
     * @return 待审批数量
     */
    public long pendingApprovalCount() {
        AuthPrincipal p = principal();
        if (p.includeChildren()) return 0;
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM emg_duty_document WHERE deleted=0 AND org_id=:orgId"
                        + " AND status='PENDING_APPROVAL'",
                new MapSqlParameterSource().addValue("orgId", p.orgId()),
                Long.class);
        return count == null ? 0 : count;
    }

    /**
     * 待当前用户签收的收发文数量。
     *
     * @return 待签收数量
     */
    public long pendingAcknowledgeCount() {
        AuthPrincipal p = principal();
        if (p.includeChildren()) return 0;
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM emg_duty_document_recipient r"
                        + " JOIN emg_duty_document d ON d.document_id=r.document_id AND d.deleted=0 AND d.status='DISTRIBUTED'"
                        + " WHERE r.deleted=0 AND r.org_id=:orgId AND r.user_id=:uid AND r.received_at IS NULL",
                new MapSqlParameterSource().addValue("orgId", p.orgId()).addValue("uid", p.userId()),
                Long.class);
        Long orgCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM emg_duty_document_org_dispatch o"
                        + " JOIN emg_duty_document d ON d.document_id=o.target_document_id AND d.deleted=0"
                        + " WHERE o.deleted=0 AND o.to_org_id=:orgId AND o.status='SENT'",
                new MapSqlParameterSource().addValue("orgId", p.orgId()),
                Long.class);
        return (count == null ? 0 : count) + (orgCount == null ? 0 : orgCount);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> create(DocumentRequest req) {
        AuthPrincipal p = writable(); validate(req);
        Counterparty counterparty = resolveCounterparty(p, req);
        String docNo = resolveDocumentNo(req.documentNo(), req.documentType());
        var params = new MapSqlParameterSource().addValue("orgId", p.orgId()).addValue("no", docNo)
                .addValue("type", req.documentType()).addValue("category", req.category().strip()).addValue("title", req.title().strip())
                .addValue("counterpartyUnit", counterparty.unit()).addValue("counterpartyOrgId", counterparty.orgId())
                .addValue("docDate", req.docDate())
                .addValue("content", req.content().strip()).addValue("level", req.confidentiality()).addValue("retention", req.retentionUntil())
                .addValue("uid", p.userId());
        try {
            jdbc.update("INSERT INTO emg_duty_document(org_id,document_no,document_type,category,title,counterparty_unit,counterparty_org_id,doc_date,content,confidentiality,retention_until,status,version,create_by,update_by) VALUES(:orgId,:no,:type,:category,:title,:counterpartyUnit,:counterpartyOrgId,:docDate,:content,:level,:retention,'DRAFT',0,:uid,:uid)", params);
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw new ServiceException("当前机构已存在相同文号，请检查");
        }
        Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", params, Long.class);
        log(p, id, "CREATE", null, "DRAFT", "登记收发文");
        snapshot(id, p);
        if (Boolean.TRUE.equals(req.submitImmediately())) {
            return submit(id, 0);
        }
        return detail(id);
    }

    /** 草稿或退回的收发文可编辑正文与属性。 */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> update(long id, int version, DocumentRequest req) {
        AuthPrincipal p = writable(); validate(req);
        Map<String,Object> doc = owned(id, p);
        String from = (String) doc.get("status");
        requireState("DRAFT".equals(from) || "RETURNED".equals(from));
        Counterparty counterparty = resolveCounterparty(p, req);
        String docNo = StringUtils.hasText(req.documentNo())
                ? req.documentNo().strip()
                : String.valueOf(doc.get("documentNo"));
        var a = new MapSqlParameterSource().addValue("id", id).addValue("org", p.orgId())
                .addValue("no", docNo).addValue("type", req.documentType())
                .addValue("category", req.category().strip()).addValue("title", req.title().strip())
                .addValue("counterpartyUnit", counterparty.unit())
                .addValue("counterpartyOrgId", counterparty.orgId()).addValue("docDate", req.docDate())
                .addValue("content", req.content().strip()).addValue("level", req.confidentiality())
                .addValue("retention", req.retentionUntil()).addValue("uid", p.userId())
                .addValue("version", version).addValue("from", from)
                .addValue("now", LocalDateTime.now(BUSINESS_ZONE));
        int n;
        try {
            n = jdbc.update("UPDATE emg_duty_document SET document_no=:no,document_type=:type,category=:category,"
                    + "title=:title,counterparty_unit=:counterpartyUnit,counterparty_org_id=:counterpartyOrgId,doc_date=:docDate,"
                    + "content=:content,confidentiality=:level,retention_until=:retention,"
                    + "version=version+1,update_by=:uid,update_time=:now "
                    + "WHERE document_id=:id AND org_id=:org AND version=:version AND status=:from AND deleted=0", a);
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw new ServiceException("当前机构已存在相同文号，请检查");
        }
        if (n != 1) throw new ServiceException("文件状态已变化，请刷新后重试");
        log(p, id, "UPDATE", from, from, "编辑收发文");
        snapshot(id, p);
        if (Boolean.TRUE.equals(req.submitImmediately())) {
            return submit(id, version + 1);
        }
        return detail(id);
    }

    /**
     * 解析来文/主送单位：选择系统内机构时校验启用且非本机构并回填标准机构名，否则按外部单位保留手工名称。
     *
     * @param p   当前操作人
     * @param req 登记/编辑请求
     * @return 机构ID与单位名称
     */
    private Counterparty resolveCounterparty(AuthPrincipal p, DocumentRequest req) {
        if (req.counterpartyOrgId() == null) {
            return new Counterparty(null, blankToNull(req.counterpartyUnit()));
        }
        if (Objects.equals(req.counterpartyOrgId(), p.orgId())) {
            throw new ServiceException("来文/主送机构不能选择本机构");
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT org_id orgId,org_name orgName FROM sys_org WHERE org_id=:orgId AND status=1 AND deleted=0",
                new MapSqlParameterSource("orgId", req.counterpartyOrgId()));
        if (rows.isEmpty()) {
            throw new ServiceException("所选系统内机构不存在或已停用");
        }
        Object orgName = rows.get(0).get("orgName");
        return new Counterparty(req.counterpartyOrgId(), orgName == null ? null : String.valueOf(orgName));
    }

    /** 草稿或退回的收发文可删撤。 */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> cancel(long id, int version) {
        AuthPrincipal p = writable();
        Map<String,Object> doc = owned(id, p);
        String from = (String) doc.get("status");
        requireState("DRAFT".equals(from) || "RETURNED".equals(from));
        var a = new MapSqlParameterSource().addValue("id", id).addValue("org", p.orgId())
                .addValue("uid", p.userId()).addValue("version", version).addValue("from", from)
                .addValue("now", LocalDateTime.now(BUSINESS_ZONE));
        // 撤销时把文号改为「原文号#C{id}」释放原号，避免同机构再登记同号时撞唯一键
        int n = jdbc.update("UPDATE emg_duty_document SET status='CANCELLED',"
                + "document_no=CONCAT(LEFT(document_no,60),'#C',document_id),version=version+1,"
                + "update_by=:uid,update_time=:now "
                + "WHERE document_id=:id AND org_id=:org AND version=:version AND status=:from AND deleted=0", a);
        if (n != 1) throw new ServiceException("文件状态已变化，请刷新后重试");
        log(p, id, "CANCEL", from, "CANCELLED", "删除/撤销收发文，原红头文号：" + doc.get("documentNo"));
        if (approvalEngineService != null) {
            approvalEngineService.cancelByBiz("DUTY_DOCUMENT", id, "撤销收发文");
        } else {
            writeDocApproval(id, p, "CANCEL", from, "CANCELLED", "撤销收发文");
        }
        return detail(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> submit(long id, int version) {
        AuthPrincipal p = writable(); Map<String,Object> doc = owned(id,p);
        String from = (String) doc.get("status"); requireState("DRAFT".equals(from) || "RETURNED".equals(from));
        if (approvalEngineService != null) {
            updateStateNoApprovalLog(id, p, version, from, "PENDING_APPROVAL", "SUBMIT", "提交审批", false);
            ApprovalInstance inst = approvalEngineService.startInstance(ApprovalStartCommand.builder()
                    .orgId(p.orgId())
                    .bizType("DUTY_DOCUMENT")
                    .bizId(id)
                    .bizNo(String.valueOf(doc.get("documentNo")))
                    .bizTitle(String.valueOf(doc.get("title")))
                    .applicantId(p.userId())
                    .applicantName(bizScope.userName())
                    .fromStatus(from)
                    .routePath("/duty/records?documents=1&docId=" + id)
                    .remark("提交审批")
                    .build());
            if (ApprovalEngineService.STATUS_PENDING.equals(inst.getStatus())) {
                notifyDocument(p.orgId(), doc, "已提交审批，等待审批", "PENDING_APPROVAL",
                        noticeService.receiversByPermission(p.orgId(), "emg:duty:document:approve"));
            }
        } else {
            updateState(id, p, version, from, "PENDING_APPROVAL", "SUBMIT", "提交审批", false);
            notifyDocument(p.orgId(), doc, "已提交审批，等待审批", "PENDING_APPROVAL",
                    noticeService.receiversByPermission(p.orgId(), "emg:duty:document:approve"));
        }
        return detail(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> approve(long id, int version, boolean approved, String opinion) {
        AuthPrincipal p = writable(); Map<String,Object> doc = detail(id);
        requireState("PENDING_APPROVAL".equals(doc.get("status")));
        ApprovalInstance handled = approvalEngineService == null ? null : (approved
                ? approvalEngineService.approveByBiz("DUTY_DOCUMENT", id, opinion)
                : approvalEngineService.rejectByBiz("DUTY_DOCUMENT", id, opinion));
        if (handled == null) {
            // 兼容升级前存量待审单据（尚无引擎实例）
            if (!StringUtils.hasText(opinion)) throw new ServiceException("请填写审批意见");
            String to = approved ? "APPROVED" : "RETURNED";
            updateState(id, p, version, "PENDING_APPROVAL", to, approved ? "APPROVE" : "RETURN", opinion.strip(), approved);
            Object creator = doc.get("createBy");
            if (creator instanceof Number number) {
                notifyDocument(p.orgId(), doc, approved ? "审批通过，可分发传阅" : "审批退回：" + opinion.strip(),
                        to, List.of(number.longValue()));
            }
        }
        return detail(id);
    }

    /** 审批引擎全部节点通过后回调：置收发文为已审批并通知登记人。 */
    @Transactional(rollbackFor = Exception.class)
    public void onApprovalApproved(Long orgId, Long id, Long operatorId, String operatorName, String remark) {
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        int n = jdbc.update("UPDATE emg_duty_document SET status='APPROVED',version=version+1,"
                        + "approved_by=:uid,approved_at=:now,update_by=:uid,update_time=:now "
                        + "WHERE document_id=:id AND org_id=:org AND status='PENDING_APPROVAL' AND deleted=0",
                new MapSqlParameterSource().addValue("id", id).addValue("org", orgId)
                        .addValue("uid", operatorId).addValue("now", now));
        if (n != 1) {
            return;
        }
        logByOperator(orgId, id, operatorId, operatorName, "APPROVE", "PENDING_APPROVAL", "APPROVED", remark);
        snapshotByOperator(id, operatorId, operatorName);
        notifyCreatorAfterApproval(orgId, id, "APPROVED", "审批通过，可分发传阅");
    }

    /** 审批引擎任一节点退回后回调：置收发文为已退回并通知登记人。 */
    @Transactional(rollbackFor = Exception.class)
    public void onApprovalRejected(Long orgId, Long id, Long operatorId, String operatorName, String remark) {
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        int n = jdbc.update("UPDATE emg_duty_document SET status='RETURNED',version=version+1,"
                        + "update_by=:uid,update_time=:now "
                        + "WHERE document_id=:id AND org_id=:org AND status='PENDING_APPROVAL' AND deleted=0",
                new MapSqlParameterSource().addValue("id", id).addValue("org", orgId)
                        .addValue("uid", operatorId).addValue("now", now));
        if (n != 1) {
            return;
        }
        logByOperator(orgId, id, operatorId, operatorName, "RETURN", "PENDING_APPROVAL", "RETURNED", remark);
        snapshotByOperator(id, operatorId, operatorName);
        notifyCreatorAfterApproval(orgId, id, "RETURNED", "审批退回：" + remark);
    }

    /** 审批引擎撤回后回调：将收发文恢复为草稿。 */
    @Transactional(rollbackFor = Exception.class)
    public void onApprovalWithdrawn(Long orgId, Long id, Long operatorId, String operatorName, String remark) {
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        int n = jdbc.update("UPDATE emg_duty_document SET status='DRAFT',version=version+1,"
                        + "update_by=:uid,update_time=:now "
                        + "WHERE document_id=:id AND org_id=:org AND status='PENDING_APPROVAL' AND deleted=0",
                new MapSqlParameterSource().addValue("id", id).addValue("org", orgId)
                        .addValue("uid", operatorId).addValue("now", now));
        if (n != 1) {
            return;
        }
        logByOperator(orgId, id, operatorId, operatorName, "WITHDRAW", "PENDING_APPROVAL", "DRAFT", remark);
        snapshotByOperator(id, operatorId, operatorName);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> distribute(long id, int version, List<Long> userIds) {
        return distribute(id, version, userIds, null);
    }

    /**
     * 分发收发文：支持本机构传阅与发文跨机构下发，跨机构下发在目标机构自动生成待签收收文。
     *
     * @param id           源收发文ID
     * @param version      乐观锁版本
     * @param userIds      本机构传阅人员，可空
     * @param targetOrgIds 跨机构下发接收机构，可空
     * @return 详情
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> distribute(long id, int version, List<Long> userIds, List<Long> targetOrgIds) {
        AuthPrincipal p = writable(); Map<String,Object> doc = detail(id);
        requireState("APPROVED".equals(doc.get("status")));
        boolean hasUsers = userIds != null && !userIds.isEmpty();
        boolean hasOrgs = targetOrgIds != null && !targetOrgIds.isEmpty();
        if (!hasUsers && !hasOrgs) {
            throw new ServiceException("请选择本机构传阅人员或跨机构下发单位");
        }
        int internalCount = 0;
        if (hasUsers) {
            if (userIds.size() > 100 || userIds.stream().distinct().count() != userIds.size()) {
                throw new ServiceException("请选择1至100位不重复的接收人");
            }
            List<Map<String,Object>> users = jdbc.queryForList("SELECT user_id userId,nick_name nickName FROM sys_user WHERE org_id=:orgId AND status=1 AND deleted=0 AND user_id IN (:ids)", new MapSqlParameterSource().addValue("orgId",p.orgId()).addValue("ids",userIds));
            if (users.size()!=userIds.size()) throw new ServiceException("接收人须为本机构启用人员");
            for (Map<String,Object> user: users) jdbc.update("INSERT INTO emg_duty_document_recipient(document_id,org_id,user_id,user_name,create_by,update_by) VALUES(:doc,:org,:uid,:name,:actor,:actor)",new MapSqlParameterSource().addValue("doc",id).addValue("org",p.orgId()).addValue("uid",user.get("userId")).addValue("name",user.get("nickName")).addValue("actor",p.userId()));
            internalCount = userIds.size();
        }
        int orgCount = 0;
        if (hasOrgs) {
            if (!"OUTGOING".equals(String.valueOf(doc.get("documentType")))) {
                throw new ServiceException("仅发文支持跨机构下发");
            }
            if (targetOrgIds.stream().anyMatch(Objects::isNull)) {
                throw new ServiceException("下发机构不能为空");
            }
            List<Long> distinctOrgIds = targetOrgIds.stream().distinct().toList();
            if (distinctOrgIds.isEmpty() || distinctOrgIds.size() > 50) {
                throw new ServiceException("请选择1至50个不重复的下发机构");
            }
            List<Map<String,Object>> orgs = jdbc.queryForList(
                    "SELECT org_id orgId,org_name orgName FROM sys_org WHERE deleted=0 AND status=1 "
                            + "AND org_id<>:selfOrg AND org_id IN (:ids) ORDER BY sort_order,org_id",
                    new MapSqlParameterSource().addValue("selfOrg", p.orgId()).addValue("ids", distinctOrgIds));
            if (orgs.size() != distinctOrgIds.size()) {
                throw new ServiceException("下发机构须为启用中的其他机构");
            }
            String fromOrgName = orgNameOf(p.orgId());
            if (!StringUtils.hasText(fromOrgName)) {
                fromOrgName = "上级机构";
            }
            String sourceNo = String.valueOf(doc.get("documentNo"));
            for (Map<String,Object> org : orgs) {
                Long toOrgId = number(org.get("orgId"));
                String toOrgName = String.valueOf(org.get("orgName"));
                String targetNo = uniqueTargetDocumentNo(toOrgId, sourceNo, id);
                var insert = new MapSqlParameterSource()
                        .addValue("orgId", toOrgId).addValue("no", targetNo)
                        .addValue("category", doc.get("category")).addValue("title", doc.get("title"))
                        .addValue("counterpartyUnit", fromOrgName)
                        .addValue("counterpartyOrgId", p.orgId())
                        .addValue("sourceDocumentId", id)
                        .addValue("sourceOrgId", p.orgId())
                        .addValue("docDate", doc.get("docDate"))
                        .addValue("content", doc.get("content"))
                        .addValue("level", doc.get("confidentiality"))
                        .addValue("retention", doc.get("retentionUntil"))
                        .addValue("uid", p.userId());
                jdbc.update("INSERT INTO emg_duty_document(org_id,document_no,document_type,category,title,"
                        + "counterparty_unit,counterparty_org_id,source_document_id,source_org_id,doc_date,content,"
                        + "confidentiality,retention_until,status,version,create_by,update_by) "
                        + "VALUES(:orgId,:no,'INCOMING',:category,:title,:counterpartyUnit,:counterpartyOrgId,"
                        + ":sourceDocumentId,:sourceOrgId,:docDate,:content,:level,:retention,'APPROVED',0,:uid,:uid)",
                        insert);
                Long targetDocId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", insert, Long.class);
                // 复制附件登记行复用同一物理文件，目标机构可直接下载；删除收文仅做逻辑删除，不清理共享物理文件
                jdbc.update("INSERT INTO emg_duty_document_attachment(org_id,document_id,file_name,stored_name,"
                                + "file_size,content_type,uploaded_by,create_by,update_by) "
                                + "SELECT :toOrgId,:targetDocId,file_name,stored_name,file_size,content_type,uploaded_by,:uid,:uid "
                                + "FROM emg_duty_document_attachment WHERE document_id=:sourceDocId AND org_id=:fromOrgId AND deleted=0",
                        new MapSqlParameterSource().addValue("toOrgId", toOrgId).addValue("targetDocId", targetDocId)
                                .addValue("uid", p.userId()).addValue("sourceDocId", id).addValue("fromOrgId", p.orgId()));
                jdbc.update("INSERT INTO emg_duty_document_org_dispatch(document_id,from_org_id,to_org_id,"
                                + "to_org_name,target_document_id,status,create_by,update_by) "
                                + "VALUES(:docId,:fromOrg,:toOrg,:toOrgName,:targetDocId,'SENT',:uid,:uid)",
                        new MapSqlParameterSource().addValue("docId", id).addValue("fromOrg", p.orgId())
                                .addValue("toOrg", toOrgId).addValue("toOrgName", toOrgName)
                                .addValue("targetDocId", targetDocId).addValue("uid", p.userId()));
                Map<String, Object> targetDoc = new java.util.LinkedHashMap<>();
                targetDoc.put("documentId", targetDocId);
                targetDoc.put("documentNo", targetNo);
                targetDoc.put("title", doc.get("title"));
                List<Long> receivers = noticeService.receiversByPermission(toOrgId, "emg:duty:document:list");
                notifyDocument(toOrgId, targetDoc, "收到跨机构来文，请及时签收", "APPROVED", receivers,
                        "/duty/records?documents=1&docId=" + targetDocId);
                orgCount++;
            }
        }
        updateState(id,p,version,"APPROVED","DISTRIBUTED","DISTRIBUTE",
                "完成文件分发：本机构传阅 " + internalCount + " 人，跨机构下发 " + orgCount + " 家",false);
        if (hasUsers) notifyDocument(p.orgId(), doc, "已分发传阅，请及时签收", "DISTRIBUTED", userIds);
        return detail(id);
    }

    /**
     * 目标机构收文文号防重：沿用原文号，若目标机构已存在同文号则追加 #R{源发文ID}。
     *
     * @param toOrgId    目标机构ID
     * @param sourceNo   原文号
     * @param sourceDocId 源发文ID
     * @return 目标机构可用文号
     */
    private String uniqueTargetDocumentNo(Long toOrgId, String sourceNo, long sourceDocId) {
        // 唯一键 uk_duty_document_no (org_id, document_no) 不含 deleted，查重必须包含已逻辑删除行
        Long exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM emg_duty_document WHERE org_id=:orgId AND document_no=:no",
                new MapSqlParameterSource().addValue("orgId", toOrgId).addValue("no", sourceNo), Long.class);
        if (exists == null || exists == 0) {
            return sourceNo;
        }
        String suffix = "#R" + sourceDocId;
        String candidate = sourceNo.length() + suffix.length() > 80
                ? sourceNo.substring(0, 80 - suffix.length()) + suffix : sourceNo + suffix;
        return candidate;
    }

    /**
     * 跨机构收文签收：仅目标机构本级可确认，条件更新抢占 SENT -> ACKNOWLEDGED 并双向记审计日志。
     *
     * @param id     目标收文ID
     * @param remark 签收说明，可空
     * @return 详情
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> acknowledgeOrg(long id, String remark) {
        AuthPrincipal p = writable();
        Map<String, Object> doc = detail(id);
        Object orgIdValue = doc.get("orgId");
        boolean ownOrg = orgIdValue instanceof Number number && number.longValue() == p.orgId();
        Object sourceIdValue = doc.get("sourceDocumentId");
        if (!ownOrg || !(sourceIdValue instanceof Number)) {
            throw new ServiceException("仅跨机构下发的收文可确认签收");
        }
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        String safeRemark = StringUtils.hasText(remark) ? remark.strip() : null;
        String actorName = bizScope.userName();
        int n = jdbc.update("UPDATE emg_duty_document_org_dispatch SET status='ACKNOWLEDGED',ack_by=:uid,"
                        + "ack_by_name=:name,ack_at=:now,ack_remark=:remark,update_by=:uid,update_time=:now "
                        + "WHERE target_document_id=:id AND to_org_id=:org AND status='SENT' AND deleted=0",
                new MapSqlParameterSource().addValue("id", id).addValue("org", p.orgId())
                        .addValue("uid", p.userId()).addValue("name", actorName)
                        .addValue("now", now).addValue("remark", safeRemark));
        if (n != 1) {
            throw new ServiceException("该跨机构来文已签收或无需跨机构回执");
        }
        String ackRemark = safeRemark == null ? "确认跨机构签收" : safeRemark;
        // 跨机构签收只改下发回执状态，收文本体状态保持不变，日志须记录真实当前状态
        String currentStatus = String.valueOf(doc.get("status"));
        logByOperator(p.orgId(), id, p.userId(), actorName, "ACKNOWLEDGE_ORG", currentStatus, currentStatus, ackRemark);
        long sourceDocId = ((Number) sourceIdValue).longValue();
        Object sourceOrgValue = doc.get("sourceOrgId");
        Long sourceOrgId = sourceOrgValue instanceof Number sn ? sn.longValue() : null;
        if (sourceOrgId != null) {
            logByOperator(sourceOrgId, sourceDocId, p.userId(), actorName, "ACKNOWLEDGE_ORG",
                    "DISTRIBUTED", "DISTRIBUTED", "接收机构 " + orgNameOf(p.orgId()) + " 已签收：" + ackRemark);
        }
        return detail(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> acknowledge(long id, String remark) {
        AuthPrincipal p = writable(); var args = new MapSqlParameterSource().addValue("id",id).addValue("org",p.orgId()).addValue("uid",p.userId()).addValue("remark",remark==null?null:remark.strip()).addValue("now",LocalDateTime.now(BUSINESS_ZONE));
        int n=jdbc.update("UPDATE emg_duty_document_recipient SET received_at=:now,receipt_remark=:remark,update_by=:uid,update_time=:now WHERE document_id=:id AND org_id=:org AND user_id=:uid AND deleted=0 AND received_at IS NULL",args);
        if(n!=1) throw new ServiceException("未找到待签收文件，或文件已签收");
        log(p,id,"ACKNOWLEDGE","DISTRIBUTED","DISTRIBUTED",StringUtils.hasText(remark)?remark.strip():"确认签收");
        return detail(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> archive(long id, int version) {
        AuthPrincipal p = writable(); Map<String,Object> doc=detail(id); String from=(String)doc.get("status");
        requireState("DISTRIBUTED".equals(from) || "APPROVED".equals(from));
        Integer pending=jdbc.queryForObject("SELECT COUNT(*) FROM emg_duty_document_recipient WHERE document_id=:id AND deleted=0 AND received_at IS NULL",new MapSqlParameterSource("id",id),Integer.class);
        Integer pendingOrg = jdbc.queryForObject("SELECT COUNT(*) FROM emg_duty_document_org_dispatch WHERE document_id=:id AND deleted=0 AND status='SENT'",new MapSqlParameterSource("id",id),Integer.class);
        int pendingTotal = (pending == null ? 0 : pending) + (pendingOrg == null ? 0 : pendingOrg);
        String remark = pendingTotal > 0 ? "文件归档（另有 " + pendingTotal + " 项未签收）" : "文件归档";
        updateState(id,p,version,from,"ARCHIVED","ARCHIVE",remark,false);
        return detail(id);
    }

    /**
     * 逻辑删除收发文（仅草稿、退回或已撤销状态，且未被交接班引用时允许删除）。
     *
     * @param id      收发文ID
     * @param version 乐观锁版本号
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(long id, int version) {
        AuthPrincipal p = writable();
        Map<String, Object> doc = detail(id);
        String status = String.valueOf(doc.get("status"));
        if (!Set.of("DRAFT", "RETURNED", "CANCELLED").contains(status)) {
            throw new ServiceException("仅草稿、退回或已撤销的收发文可删除");
        }
        Integer refCount = jdbc.queryForObject(
                "SELECT COUNT(1) FROM emg_duty_handover_item WHERE source='DOCUMENT' AND source_ref_id=:id",
                new MapSqlParameterSource("id", id),
                Integer.class);
        if (refCount != null && refCount > 0) {
            throw new ServiceException("该收发文已被交接班引用，不能删除");
        }
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        var args = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("org", p.orgId())
                .addValue("uid", p.userId())
                .addValue("version", version)
                .addValue("status", status)
                .addValue("now", now);
        int n = jdbc.update(
                "UPDATE emg_duty_document SET deleted=1,version=version+1,update_by=:uid,update_time=:now,"
                        + "document_no=CASE WHEN document_no LIKE '%#C%' OR document_no LIKE '%#D%' THEN document_no "
                        + "ELSE CONCAT(LEFT(document_no,60),'#D',document_id) END "
                        + "WHERE document_id=:id AND org_id=:org AND version=:version AND status=:status AND deleted=0",
                args);
        if (n != 1) {
            throw new ServiceException("文件状态已变化，请刷新后重试");
        }
        jdbc.update(
                "UPDATE emg_duty_document_recipient SET deleted=1,update_by=:uid,update_time=:now "
                        + "WHERE document_id=:id AND org_id=:org AND deleted=0",
                new MapSqlParameterSource().addValue("id", id).addValue("org", p.orgId())
                        .addValue("uid", p.userId()).addValue("now", now));
        if (operationLogRecorder != null) {
            operationLogRecorder.record("信息记录", "删除", "收发文", String.valueOf(id),
                    "删除收发文：" + String.valueOf(doc.get("documentNo")) + " " + String.valueOf(doc.get("title")));
        }
    }

    private void updateState(long id,AuthPrincipal p,int version,String from,String to,String action,String remark,boolean approval){
        updateStateNoApprovalLog(id, p, version, from, to, action, remark, approval);
        writeDocApproval(id, p, action, from, to, remark);
    }

    private void updateStateNoApprovalLog(long id,AuthPrincipal p,int version,String from,String to,String action,String remark,boolean approval){
        var a=new MapSqlParameterSource().addValue("id",id).addValue("org",p.orgId()).addValue("uid",p.userId()).addValue("version",version).addValue("from",from).addValue("to",to).addValue("approved",approval).addValue("now",LocalDateTime.now(BUSINESS_ZONE));
        int n=jdbc.update("UPDATE emg_duty_document SET status=:to,version=version+1,update_by=:uid,update_time=:now,approved_by=IF(:approved,:uid,approved_by),approved_at=IF(:approved,:now,approved_at),archived_at=IF(:to='ARCHIVED',:now,archived_at) WHERE document_id=:id AND org_id=:org AND version=:version AND status=:from AND deleted=0",a);
        if(n!=1) throw new ServiceException("文件状态已变化，请刷新后重试"); log(p,id,action,from,to,remark); snapshot(id,p);
    }

    private void logByOperator(Long orgId, Long id, Long operatorId, String operatorName, String action, String from, String to, String remark) {
        jdbc.update("INSERT INTO emg_duty_document_log(document_id,org_id,action,actor_id,actor_name,remark,from_status,to_status,create_by,update_by) VALUES(:id,:org,:action,:uid,:name,:remark,:from,:to,:uid,:uid)",
                new MapSqlParameterSource().addValue("id", id).addValue("org", orgId).addValue("action", action)
                        .addValue("uid", operatorId).addValue("name", operatorName).addValue("remark", remark)
                        .addValue("from", from).addValue("to", to));
    }

    private void snapshotByOperator(Long id, Long operatorId, String operatorName) {
        jdbc.update("INSERT INTO emg_duty_document_version(org_id,document_id,version,status,title,content,change_by,change_name,create_by,update_by)"
                        + " SELECT org_id,document_id,version,status,title,content,:uid,:name,:uid,:uid"
                        + " FROM emg_duty_document WHERE document_id=:id",
                new MapSqlParameterSource().addValue("id", id).addValue("uid", operatorId).addValue("name", operatorName));
    }

    private void notifyCreatorAfterApproval(Long orgId, Long id, String toStatus, String actionText) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT document_id documentId,document_no documentNo,title,create_by createBy FROM emg_duty_document WHERE document_id=:id",
                new MapSqlParameterSource("id", id));
        if (rows.isEmpty()) return;
        Map<String, Object> doc = rows.get(0);
        Object creator = doc.get("createBy");
        if (creator instanceof Number number) {
            notifyDocument(orgId, doc, actionText, toStatus, List.of(number.longValue()));
        }
    }

    /**
     * 收发文统一审批留痕（bizType = DUTY_DOCUMENT）。
     * <p>
     * 提交审批记 SUBMIT、审批通过记 APPROVE、退回记 REJECT、撤销记 CANCEL；
     * 分发传阅与归档属于业务动作，只进流转日志不进审批记录。
     *
     * @param id     收发文ID
     * @param p      操作人
     * @param action 动作
     * @param from   动作前状态
     * @param to     动作后状态
     * @param remark 审批意见
     */
    private void writeDocApproval(long id, AuthPrincipal p, String action, String from, String to, String remark) {
        if (!Set.of("SUBMIT", "APPROVE", "RETURN", "CANCEL").contains(action)) {
            return;
        }
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT document_no documentNo,title FROM emg_duty_document WHERE document_id=:id",
                    new MapSqlParameterSource("id", id));
            if (rows.isEmpty()) {
                return;
            }
            Map<String, Object> doc = rows.get(0);
            ApprovalCommand cmd = ApprovalCommand.builder()
                    .orgId(p.orgId())
                    .bizType("DUTY_DOCUMENT")
                    .bizId(id)
                    .bizNo(String.valueOf(doc.get("documentNo")))
                    .bizTitle(String.valueOf(doc.get("title")))
                    .fromStatus(from)
                    .toStatus(to)
                    .operatorId(p.userId())
                    .operatorName(bizScope.userName())
                    .remark(remark)
                    .build();
            switch (action) {
                case "SUBMIT" -> approvalPort.submit(cmd);
                case "APPROVE" -> approvalPort.approve(cmd);
                case "RETURN" -> approvalPort.reject(cmd);
                case "CANCEL" -> approvalPort.cancel(cmd);
                default -> {
                    // 其它动作不写审批记录
                }
            }
        } catch (RuntimeException ex) {
            // 审批留痕失败不得回滚已完成的收发文流转
            log.warn("收发文审批留痕失败：documentId={}", id, ex);
        }
    }

    /**
     * 记录一份当前版本快照，供追溯查看。
     *
     * @param id 收发文ID
     * @param p  当前操作人
     */
    private void snapshot(long id, AuthPrincipal p) {
        jdbc.update("INSERT INTO emg_duty_document_version(org_id,document_id,version,status,title,content,change_by,change_name,create_by,update_by)"
                + " SELECT org_id,document_id,version,status,title,content,:uid,(SELECT nick_name FROM sys_user WHERE user_id=:uid),:uid,:uid"
                + " FROM emg_duty_document WHERE document_id=:id",
                new MapSqlParameterSource().addValue("id", id).addValue("uid", p.userId()));
    }

    /**
     * 上传收发文附件，仅登记人可上传。
     *
     * @param id   收发文ID
     * @param file 附件
     * @return 详情
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> uploadAttachment(long id, MultipartFile file) {
        AuthPrincipal p = writable();
        Map<String,Object> doc = owned(id, p);
        if (!Set.of("DRAFT", "RETURNED").contains(String.valueOf(doc.get("status")))) {
            throw new ServiceException("仅草稿或已退回的收发文可以上传附件");
        }
        if (file == null || file.isEmpty()) throw new ServiceException("请选择要上传的附件");
        if (file.getSize() > maxAttachmentBytes) {
            throw new ServiceException("单个附件不能超过 " + (maxAttachmentBytes / 1024 / 1024) + "MB");
        }
        FileStorageService.StoredFile stored = fileStorageService.store(file, "duty-document");
        String storedName = stored.storedName();
        try {
            jdbc.update("INSERT INTO emg_duty_document_attachment(org_id,document_id,file_name,stored_name,file_size,content_type,uploaded_by,create_by,update_by)"
                            + " VALUES(:org,:doc,:name,:stored,:size,:type,:uid,:uid,:uid)",
                    new MapSqlParameterSource().addValue("org", p.orgId()).addValue("doc", id)
                            .addValue("name", stored.originalName()).addValue("stored", storedName)
                            .addValue("size", stored.size()).addValue("type", stored.contentType())
                            .addValue("uid", p.userId()));
        } catch (RuntimeException ex) {
            // 附件表登记失败必须清理已落盘文件，避免孤儿文件堆积
            fileStorageService.delete("duty-document/" + storedName);
            throw ex;
        }
        return detail(id);
    }

    /**
     * 交接班用：查询本机构待审批与待签收的收发文。
     *
     * @param orgId 机构ID
     * @return 收发文摘要列表
     */
    public List<Map<String, Object>> pendingHandoverDocs(Long orgId) {
        return jdbc.queryForList("SELECT document_id documentId,document_no documentNo,title,status"
                + " FROM emg_duty_document WHERE org_id=:org AND deleted=0"
                + " AND (status='PENDING_APPROVAL' OR (status='DISTRIBUTED' AND EXISTS ("
                + "   SELECT 1 FROM emg_duty_document_recipient r WHERE r.document_id=emg_duty_document.document_id"
                + "   AND r.received_at IS NULL AND r.deleted=0)))"
                + " ORDER BY create_time DESC LIMIT 50", new MapSqlParameterSource("org", orgId));
    }

    /**
     * 下载收发文附件。
     *
     * @param attachmentId 附件ID
     * @return 文件流
     */
    public org.springframework.http.ResponseEntity<org.springframework.core.io.Resource> downloadAttachment(long attachmentId) {
        AuthPrincipal p = principal();
        Set<Long> orgIds = p.includeChildren() ? orgScopeService.getOrgAndDescendantIds(p.orgId()) : java.util.Set.of(p.orgId());
        var params = new MapSqlParameterSource().addValue("id", attachmentId).addValue("orgIds", orgIds);
        Map<String, Object> row;
        try {
            row = jdbc.queryForMap("SELECT a.stored_name storedName,a.file_name fileName,a.content_type contentType"
                    + " FROM emg_duty_document_attachment a JOIN emg_duty_document d ON d.document_id=a.document_id"
                    + " WHERE a.attachment_id=:id AND a.deleted=0 AND d.deleted=0 AND a.org_id IN (:orgIds)", params);
        } catch (org.springframework.dao.EmptyResultDataAccessException e) {
            throw new ServiceException("附件不存在或不在当前范围");
        }
        java.io.InputStream inputStream = fileStorageService.openStream("duty-document/" + row.get("storedName"));
        // 统一按扩展名映射安全媒体类型，不信任库里存的历史 contentType
        return AttachmentSecurityPolicy
                .applyDownloadHeaders(org.springframework.http.ResponseEntity.ok(), String.valueOf(row.get("fileName")))
                .body(new org.springframework.core.io.InputStreamResource(inputStream));
    }
    /**
     * 收发文流转站内信：提交审批、审批退回、分发传阅三个关键节点必达。
     *
     * @param orgId     机构
     * @param doc       收发文
     * @param action    动作描述
     * @param toStatus  目标状态
     * @param receivers 接收人
     */
    private void notifyDocument(Long orgId, Map<String, Object> doc, String action, String toStatus,
                                List<Long> receivers) {
        notifyDocument(orgId, doc, action, toStatus, receivers, "/duty/records?documents=1");
    }

    /**
     * 收发文流转站内信：可指定跳转路径（跨机构来文直达目标收文详情）。
     *
     * @param orgId     机构
     * @param doc       收发文
     * @param action    动作描述
     * @param toStatus  目标状态
     * @param receivers 接收人
     * @param bizPath   前端跳转路径
     */
    private void notifyDocument(Long orgId, Map<String, Object> doc, String action, String toStatus,
                                List<Long> receivers, String bizPath) {
        if (receivers == null || receivers.isEmpty()) {
            return;
        }
        try {
            Map<String, String> vars = new java.util.LinkedHashMap<>();
            vars.put("orgName", orgNameOf(orgId));
            vars.put("docTitle", String.valueOf(doc.getOrDefault("title", "收发文")));
            vars.put("docNo", String.valueOf(doc.getOrDefault("documentNo", "")));
            vars.put("action", action);
            String title = templateService.title(orgId, "DOCUMENT_FLOW", vars);
            if (!StringUtils.hasText(title)) {
                return;
            }
            Object documentId = doc.get("documentId");
            Long bizId = documentId instanceof Number number ? number.longValue() : null;
            noticeService.push(NoticeMessage.builder()
                    .sceneCode("DOCUMENT_FLOW")
                    .orgId(orgId)
                    .bizType("DUTY_DOCUMENT")
                    .bizId(bizId)
                    .bizPath(bizPath)
                    .title(title)
                    .content(templateService.content(orgId, "DOCUMENT_FLOW", vars))
                    .dedupKey("DOCUMENT:" + bizId + ":" + toStatus + ":" + System.currentTimeMillis())
                    .receiverIds(receivers)
                    .build());
        } catch (RuntimeException ex) {
            log.warn("收发文通知失败：docId={}", doc.get("documentId"), ex);
        }
    }

    private String orgNameOf(Long orgId) {
        // 统一委托 BizScope，异常时返回空串不阻断流转
        try {
            return bizScope.orgName(orgId);
        } catch (RuntimeException ex) {
            return "";
        }
    }

    private void log(AuthPrincipal p,long id,String action,String from,String to,String remark){
        jdbc.update("INSERT INTO emg_duty_document_log(document_id,org_id,action,actor_id,actor_name,remark,from_status,to_status,create_by,update_by) VALUES(:id,:org,:action,:uid,(SELECT nick_name FROM sys_user WHERE user_id=:uid),:remark,:from,:to,:uid,:uid)",new MapSqlParameterSource().addValue("id",id).addValue("org",p.orgId()).addValue("action",action).addValue("uid",p.userId()).addValue("remark",remark).addValue("from",from).addValue("to",to));
    }
    private Map<String,Object> owned(long id,AuthPrincipal p){Map<String,Object> doc=detail(id);if(number(doc.get("createBy"))!=p.userId())throw new AccessDeniedException("仅收发文登记人可执行此操作");return doc;}
    private void validate(DocumentRequest r){if(r==null||!StringUtils.hasText(r.documentType())||!StringUtils.hasText(r.category())||!StringUtils.hasText(r.title())||!StringUtils.hasText(r.content()))throw new ServiceException("类型、分类、主题和正文均为必填项");if(!List.of("INCOMING","OUTGOING").contains(r.documentType()))throw new ServiceException("收发文类型无效");if(!List.of("PUBLIC","INTERNAL","CONFIDENTIAL").contains(r.confidentiality()))throw new ServiceException("密级无效");}
    private String resolveDocumentNo(String raw, String documentType){if(StringUtils.hasText(raw))return raw.strip();String prefix="INCOMING".equals(documentType)?"SW-":"FW-";return prefix+LocalDateTime.now(BUSINESS_ZONE).format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))+"-"+String.format("%03d",(int)(Math.abs(System.nanoTime())%1000));}
    private AuthPrincipal writable(){AuthPrincipal p=principal();if(p.includeChildren())throw new AccessDeniedException("监管视图只读");return p;}
    private AuthPrincipal principal(){return SecurityUtils.getCurrentPrincipal().orElseThrow(()->new AccessDeniedException("登录已失效"));}
    private static void requireState(boolean ok){if(!ok)throw new ServiceException("当前文件状态不支持此操作");}
    private static long number(Object n){return ((Number)n).longValue();}
    private static String blankToNull(String s){return s==null||s.isBlank()?null:s.strip();}
    private static String contains(String s){return s==null||s.isBlank()?null:"%"+s.strip().replace("%","\\%").replace("_","\\_")+"%";}
    public record DocumentRequest(String documentNo,String documentType,String category,String title,String content,String confidentiality,java.time.LocalDate retentionUntil,String counterpartyUnit,java.time.LocalDate docDate,Boolean submitImmediately,Long counterpartyOrgId){}

    /** 来文/主送单位解析结果：系统内机构ID（外部单位为空）与展示名称。 */
    private record Counterparty(Long orgId, String unit) {}
}





package com.jtzn.emergency.common.approval;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.approval.mapper.ApprovalFlowDefMapper;
import com.jtzn.emergency.common.approval.mapper.ApprovalFlowNodeMapper;
import com.jtzn.emergency.common.approval.mapper.ApprovalInstanceMapper;
import com.jtzn.emergency.common.approval.mapper.ApprovalRecordMapper;
import com.jtzn.emergency.common.notice.NoticeMessage;
import com.jtzn.emergency.common.notice.NoticeService;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.system.mapper.SysUserRoleMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 统一可配置审批引擎服务：
 * <ul>
 *   <li>流程定义与节点配置（平台默认 org_id=0 + 本机构覆盖）</li>
 *   <li>审批实例生命周期流转（发起、多级通过、退回、撤回、作废、免审直通）</li>
 *   <li>全局审批中心查询（待我审批 / 我发起的 / 我已审批 / 全部）</li>
 * </ul>
 * 本类严禁直接依赖业务模块 Mapper 或 Service，所有业务状态回写均通过 {@link ApprovalLifecycleCallback} SPI 完成。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApprovalEngineService {

    /** 业务时区：北京时间 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private static final long PLATFORM_DEFAULT_ORG_ID = 0L;
    private static final int MAX_NODES = 8;
    private static final Set<String> VALID_APPROVER_TYPES = Set.of("PERMISSION", "ROLE", "USER");

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_WITHDRAWN = "WITHDRAWN";
    public static final String STATUS_CANCELLED = "CANCELLED";

    private static final Map<String, String> BIZ_TYPE_LABELS = Map.ofEntries(
            Map.entry("DUTY_DOCUMENT", "收发文审批"),
            Map.entry("PATROL_PLAN", "日常巡查审批"),
            Map.entry("ASSURANCE_TASK", "保障任务验收"),
            Map.entry("ATTENDANCE_APP", "考勤请假加班审批"),
            Map.entry("DUTY_TRANSFER", "值班转办交办审批"),
            Map.entry("PLAN_DOC", "应急预案审批"),
            Map.entry("PLAN_TEMPLATE_APPLY", "预案模板使用申请"),
            Map.entry("KNOWLEDGE_DOC", "知识文献审核"),
            Map.entry("STOCK_MOVE", "物资出入库审批"),
            Map.entry("STOCK_CHECK", "物资盘点审批"),
            Map.entry("STOCK_TRANSFER", "物资调拨审批"),
            Map.entry("EVAL_REPORT", "评估报告审核")
    );

    private final ApprovalFlowDefMapper flowDefMapper;
    private final ApprovalFlowNodeMapper flowNodeMapper;
    private final ApprovalInstanceMapper instanceMapper;
    private final ApprovalRecordMapper recordMapper;
    private final ApprovalPort approvalPort;
    private final BizScope bizScope;
    private final SysUserRoleMapper userRoleMapper;
    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectProvider<ApprovalLifecycleCallback> callbacksProvider;

    @Autowired(required = false)
    private NoticeService noticeService;

    @Autowired(required = false)
    private List<ApprovalAccessPolicy> accessPolicies;

    // ==================== 一、流程配置管理 ====================

    /**
     * 查询当前机构生效的全部审批流程定义及节点列表（本机构覆盖优先于平台默认）。
     *
     * @return 流程视图列表
     */
    public List<Map<String, Object>> listFlows() {
        Long orgId = bizScope.currentOrgId();
        List<ApprovalFlowDef> defaults = flowDefMapper.selectList(
                new LambdaQueryWrapper<ApprovalFlowDef>()
                        .eq(ApprovalFlowDef::getOrgId, PLATFORM_DEFAULT_ORG_ID)
                        .orderByAsc(ApprovalFlowDef::getFlowId));
        List<ApprovalFlowDef> overrides = flowDefMapper.selectList(
                new LambdaQueryWrapper<ApprovalFlowDef>()
                        .eq(ApprovalFlowDef::getOrgId, orgId));
        Map<String, ApprovalFlowDef> overrideMap = overrides.stream()
                .collect(Collectors.toMap(ApprovalFlowDef::getBizType, f -> f, (a, b) -> b));

        List<ApprovalFlowDef> effective = new ArrayList<>();
        for (ApprovalFlowDef def : defaults) {
            effective.add(overrideMap.getOrDefault(def.getBizType(), def));
        }

        List<Long> allFlowIds = java.util.stream.Stream.concat(
                        defaults.stream().map(ApprovalFlowDef::getFlowId),
                        effective.stream().map(ApprovalFlowDef::getFlowId))
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, List<ApprovalFlowNode>> nodeMap = loadNodesByFlowIds(allFlowIds);
        Map<String, String> defaultPermissionMap = new HashMap<>();
        for (ApprovalFlowDef def : defaults) {
            String defaultPerm = extractDefaultPermission(nodeMap.getOrDefault(def.getFlowId(), List.of()));
            if (defaultPerm != null) {
                defaultPermissionMap.put(def.getBizType(), defaultPerm);
            }
        }
        Map<String, String> approverLabelCache = buildApproverLabelCache(orgId);

        List<Map<String, Object>> result = new ArrayList<>();
        for (ApprovalFlowDef flow : effective) {
            List<ApprovalFlowNode> nodes = nodeMap.getOrDefault(flow.getFlowId(), List.of());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("flowId", flow.getFlowId());
            row.put("orgId", flow.getOrgId());
            row.put("bizType", flow.getBizType());
            row.put("flowName", flow.getFlowName());
            row.put("moduleName", flow.getModuleName());
            row.put("enabled", flow.getEnabled());
            row.put("allowWithdraw", flow.getAllowWithdraw());
            row.put("remark", flow.getRemark());
            row.put("defaultPermission", defaultPermissionMap.get(flow.getBizType()));
            row.put("customized", !Objects.equals(flow.getOrgId(), PLATFORM_DEFAULT_ORG_ID));
            row.put("updateTime", flow.getUpdateTime());
            row.put("nodes", nodes.stream().map(n -> toNodeView(n, approverLabelCache)).toList());
            result.add(row);
        }
        return result;
    }

    /**
     * 保存本机构对指定业务类型的审批流程配置（覆盖平台默认）。
     *
     * @param bizType 业务类型编码
     * @param req     配置请求
     * @return 保存后的流程视图
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> saveOrgFlow(String bizType, FlowSaveRequest req) {
        bizScope.assertLocalWrite();
        bizScope.requirePermission("emg:config:approval:edit");
        String normalizedType = normalizeBizType(bizType);
        ApprovalFlowDef baseDef = flowDefMapper.selectOne(new LambdaQueryWrapper<ApprovalFlowDef>()
                .eq(ApprovalFlowDef::getOrgId, PLATFORM_DEFAULT_ORG_ID)
                .eq(ApprovalFlowDef::getBizType, normalizedType));
        if (baseDef == null) {
            throw new ServiceException("不支持的审批业务类型：" + normalizedType);
        }
        if (req == null) {
            throw new ServiceException("流程配置参数不能为空");
        }
        int enabled = req.getEnabled() != null && req.getEnabled() == 1 ? 1 : 0;
        int allowWithdraw = req.getAllowWithdraw() != null && req.getAllowWithdraw() == 1 ? 1 : 0;
        Long orgId = bizScope.currentOrgId();
        if (enabled == 0) {
            long pendingCount = instanceMapper.selectCount(new LambdaQueryWrapper<ApprovalInstance>()
                    .eq(ApprovalInstance::getOrgId, orgId)
                    .eq(ApprovalInstance::getBizType, normalizedType)
                    .eq(ApprovalInstance::getStatus, STATUS_PENDING));
            if (pendingCount > 0) {
                throw new ServiceException("当前业务仍有 " + pendingCount + " 条在途待审单据，请先办结后再切换为免审直通");
            }
        }
        List<FlowNodeRequest> reqNodes = enabled == 1 && req.getNodes() != null ? req.getNodes() : List.of();
        if (enabled == 1) {
            if (reqNodes.isEmpty()) {
                throw new ServiceException("启用审批时至少需要配置 1 个审批节点");
            }
            if (reqNodes.size() > MAX_NODES) {
                throw new ServiceException("单个审批流程最多支持 " + MAX_NODES + " 个节点");
            }
            for (int i = 0; i < reqNodes.size(); i++) {
                FlowNodeRequest n = reqNodes.get(i);
                if (!StringUtils.hasText(n.getNodeName())) {
                    throw new ServiceException("第 " + (i + 1) + " 步节点名称不能为空");
                }
                String type = n.getApproverType() == null ? "" : n.getApproverType().trim().toUpperCase(Locale.ROOT);
                if (!VALID_APPROVER_TYPES.contains(type)) {
                    throw new ServiceException("第 " + (i + 1) + " 步审批人类型无效");
                }
                if (!StringUtils.hasText(n.getApproverValue())) {
                    throw new ServiceException("第 " + (i + 1) + " 步必须指定审批人/角色/权限");
                }
                if ("USER".equals(type)) {
                    validateOrgUser(orgId, n.getApproverValue().trim(), i + 1);
                } else if ("ROLE".equals(type)) {
                    validateOrgRole(orgId, n.getApproverValue().trim(), i + 1);
                } else if ("PERMISSION".equals(type)) {
                    validateOrgPermission(orgId, n.getApproverValue().trim(), i + 1);
                }
            }
        }

        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        ApprovalFlowDef existing = flowDefMapper.selectOne(new LambdaQueryWrapper<ApprovalFlowDef>()
                .eq(ApprovalFlowDef::getOrgId, orgId)
                .eq(ApprovalFlowDef::getBizType, normalizedType));

        ApprovalFlowDef target;
        if (existing != null) {
            existing.setFlowName(StringUtils.hasText(req.getFlowName()) ? truncate(req.getFlowName(), 100) : baseDef.getFlowName());
            existing.setEnabled(enabled);
            existing.setAllowWithdraw(allowWithdraw);
            String resolvedRemark = req.getRemark() != null
                    ? truncate(req.getRemark(), 300)
                    : (StringUtils.hasText(existing.getRemark()) ? existing.getRemark() : baseDef.getRemark());
            existing.setRemark(resolvedRemark);
            existing.setUpdateBy(bizScope.userId());
            existing.setUpdateTime(now);
            flowDefMapper.updateById(existing);
            target = existing;
            jdbc.update("DELETE FROM emg_approval_flow_node WHERE flow_id = :flowId",
                    Map.of("flowId", existing.getFlowId()));
        } else {
            // 若曾存在逻辑删除行，先物理清理，避免触发唯一索引冲突
            jdbc.update("DELETE FROM emg_approval_flow_def WHERE org_id = :orgId AND biz_type = :bizType AND deleted = 1",
                    Map.of("orgId", orgId, "bizType", normalizedType));
            ApprovalFlowDef created = new ApprovalFlowDef();
            created.setOrgId(orgId);
            created.setBizType(normalizedType);
            created.setFlowName(StringUtils.hasText(req.getFlowName()) ? truncate(req.getFlowName(), 100) : baseDef.getFlowName());
            created.setModuleName(baseDef.getModuleName());
            created.setEnabled(enabled);
            created.setAllowWithdraw(allowWithdraw);
            created.setRemark(req.getRemark() != null ? truncate(req.getRemark(), 300) : baseDef.getRemark());
            created.setCreateBy(bizScope.userId());
            created.setCreateTime(now);
            created.setUpdateBy(bizScope.userId());
            created.setUpdateTime(now);
            created.setDeleted(0);
            flowDefMapper.insert(created);
            target = created;
        }

        List<ApprovalFlowNode> savedNodes = new ArrayList<>();
        for (int i = 0; i < reqNodes.size(); i++) {
            FlowNodeRequest nr = reqNodes.get(i);
            ApprovalFlowNode node = new ApprovalFlowNode();
            node.setFlowId(target.getFlowId());
            node.setStepNo(i + 1);
            node.setNodeName(truncate(nr.getNodeName(), 64));
            node.setApproverType(nr.getApproverType().trim().toUpperCase(Locale.ROOT));
            node.setApproverValue(truncate(nr.getApproverValue(), 128));
            node.setPassOpinionRequired(nr.getPassOpinionRequired() != null && nr.getPassOpinionRequired() == 1 ? 1 : 0);
            node.setRejectOpinionRequired(nr.getRejectOpinionRequired() == null || nr.getRejectOpinionRequired() == 1 ? 1 : 0);
            node.setCreateBy(bizScope.userId());
            node.setCreateTime(now);
            node.setUpdateBy(bizScope.userId());
            node.setUpdateTime(now);
            node.setDeleted(0);
            flowNodeMapper.insert(node);
            savedNodes.add(node);
        }

        // 同步本机构该流程的在途待审实例，防止删除旧节点后步骤条空白或越级跳步
        syncPendingInstances(orgId, normalizedType, target.getFlowId(), target.getFlowId(), savedNodes, now);

        Map<String, String> labelCache = buildApproverLabelCache(orgId);
        String defaultPermission = extractDefaultPermission(loadNodes(baseDef.getFlowId()));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("flowId", target.getFlowId());
        result.put("orgId", target.getOrgId());
        result.put("bizType", target.getBizType());
        result.put("flowName", target.getFlowName());
        result.put("moduleName", target.getModuleName());
        result.put("enabled", target.getEnabled());
        result.put("allowWithdraw", target.getAllowWithdraw());
        result.put("remark", target.getRemark());
        result.put("defaultPermission", defaultPermission);
        result.put("customized", true);
        result.put("updateTime", target.getUpdateTime());
        result.put("nodes", savedNodes.stream().map(n -> toNodeView(n, labelCache)).toList());
        return result;
    }

    /**
     * 恢复本机构指定业务类型的流程为平台默认配置。
     *
     * @param bizType 业务类型编码
     */
    @Transactional(rollbackFor = Exception.class)
    public void resetOrgFlow(String bizType) {
        bizScope.assertLocalWrite();
        bizScope.requirePermission("emg:config:approval:edit");
        String normalizedType = normalizeBizType(bizType);
        Long orgId = bizScope.currentOrgId();
        List<Long> flowIds = jdbc.queryForList(
                "SELECT flow_id FROM emg_approval_flow_def WHERE org_id = :orgId AND biz_type = :bizType",
                Map.of("orgId", orgId, "bizType", normalizedType), Long.class);
        if (!flowIds.isEmpty()) {
            // 先将在途待审实例重绑到平台默认流程，避免删除机构覆盖流程后在途单据失去节点定义
            ApprovalFlowDef defaultFlow = flowDefMapper.selectOne(new LambdaQueryWrapper<ApprovalFlowDef>()
                    .eq(ApprovalFlowDef::getOrgId, PLATFORM_DEFAULT_ORG_ID)
                    .eq(ApprovalFlowDef::getBizType, normalizedType));
            if (defaultFlow != null) {
                List<ApprovalFlowNode> defaultNodes = loadNodes(defaultFlow.getFlowId());
                LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
                for (Long oldFlowId : flowIds) {
                    syncPendingInstances(orgId, normalizedType, oldFlowId, defaultFlow.getFlowId(), defaultNodes, now);
                }
            }
            jdbc.update("DELETE FROM emg_approval_flow_node WHERE flow_id IN (:ids)", Map.of("ids", flowIds));
            jdbc.update("DELETE FROM emg_approval_flow_def WHERE flow_id IN (:ids)", Map.of("ids", flowIds));
        }
    }

    /**
     * 审批节点设计器下拉候选项：严格限定本单位启用角色、本单位人员及本单位已授权审批权限。
     *
     * @return 候选项字典
     */
    public Map<String, Object> approverOptions() {
        Long orgId = bizScope.currentOrgId();
        List<Map<String, Object>> roles = jdbc.queryForList(
                "SELECT role_code AS value, role_name AS label FROM sys_role " +
                        "WHERE org_id = :orgId AND deleted = 0 AND status = 1 ORDER BY role_id",
                Map.of("orgId", orgId));
        List<Map<String, Object>> users = jdbc.queryForList(
                "SELECT CAST(user_id AS CHAR) AS value, nick_name AS label, username " +
                        "FROM sys_user WHERE org_id = :orgId AND deleted = 0 AND status = 1 ORDER BY user_id",
                Map.of("orgId", orgId));
        List<Map<String, Object>> permissions = jdbc.queryForList(
                "SELECT m.perms AS value, " +
                        "MIN(CASE WHEN COALESCE(po.menu_name, p.menu_name) IS NOT NULL " +
                        "AND COALESCE(po.menu_name, p.menu_name) <> '' " +
                        "THEN CONCAT(COALESCE(po.menu_name, p.menu_name), ' / ', COALESCE(o.menu_name, m.menu_name)) " +
                        "ELSE COALESCE(o.menu_name, m.menu_name) END) AS label " +
                        "FROM sys_menu m " +
                        "LEFT JOIN sys_org_menu_override o ON o.menu_id = m.menu_id AND o.org_id = :orgId " +
                        "LEFT JOIN sys_menu p ON p.menu_id = m.parent_id AND p.deleted = 0 " +
                        "LEFT JOIN sys_org_menu_override po ON po.menu_id = p.menu_id AND po.org_id = :orgId " +
                        "WHERE m.deleted = 0 AND COALESCE(o.status, m.status) = 1 " +
                        "AND m.perms IS NOT NULL AND m.perms <> '' " +
                        "AND (m.perms LIKE '%approve%' OR m.perms LIKE '%review%' OR m.perms LIKE '%accept%' " +
                        "OR m.perms LIKE '%confirm%' OR m.perms LIKE '%audit%') " +
                        "AND EXISTS (" +
                        "    SELECT 1 FROM sys_role_menu rm " +
                        "    JOIN sys_role r ON r.role_id = rm.role_id AND r.deleted = 0 AND r.status = 1 " +
                        "    WHERE rm.menu_id = m.menu_id AND r.org_id = :orgId" +
                        ") " +
                        "GROUP BY m.perms ORDER BY m.perms",
                Map.of("orgId", orgId));
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("roles", roles);
        res.put("users", users);
        res.put("permissions", permissions);
        return res;
    }

    // ==================== 二、审批引擎核心流转 ====================

    /**
     * 发起统一审批实例。
     * <p>
     * 若命中流程为「免审直通」（enabled=0 或无节点），立即自动通过并回调 {@link ApprovalLifecycleCallback#onApproved}；
     * 否则进入第 1 步待审状态。
     *
     * @param cmd 发起审批命令
     * @return 新建的审批实例（可检查 {@code STATUS_APPROVED.equals(inst.getStatus())} 判断是否免审直通）
     */
    @Transactional(rollbackFor = Exception.class)
    public ApprovalInstance startInstance(ApprovalStartCommand cmd) {
        if (cmd == null || cmd.getOrgId() == null || !StringUtils.hasText(cmd.getBizType()) || cmd.getBizId() == null) {
            throw new ServiceException("发起审批缺少机构、业务类型或业务ID");
        }
        String bizType = normalizeBizType(cmd.getBizType());
        Long orgId = cmd.getOrgId();
        Long applicantId = cmd.getApplicantId() != null ? cmd.getApplicantId() : bizScope.userId();
        String applicantName = StringUtils.hasText(cmd.getApplicantName())
                ? cmd.getApplicantName().strip() : bizScope.userName();
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);

        // 先将同单据残留的 PENDING 实例置为 CANCELLED，避免出现双待审实例
        cancelPendingSilently(bizType, cmd.getBizId(), now);

        ApprovalFlowDef flow = resolveEffectiveFlow(orgId, bizType);
        List<ApprovalFlowNode> nodes = flow == null ? List.of() : loadNodes(flow.getFlowId());

        boolean autoPass = flow == null || !Objects.equals(flow.getEnabled(), 1) || nodes.isEmpty();

        ApprovalInstance instance = new ApprovalInstance();
        instance.setOrgId(orgId);
        instance.setFlowId(flow != null ? flow.getFlowId() : 0L);
        instance.setBizType(bizType);
        instance.setBizId(cmd.getBizId());
        instance.setBizNo(truncate(cmd.getBizNo(), 64));
        instance.setBizTitle(truncate(StringUtils.hasText(cmd.getBizTitle()) ? cmd.getBizTitle() : bizType + "#" + cmd.getBizId(), 200));
        instance.setApplicantId(applicantId);
        instance.setApplicantName(truncate(applicantName, 64));
        instance.setRoutePath(truncate(cmd.getRoutePath(), 200));
        instance.setCreateBy(applicantId);
        instance.setCreateTime(now);
        instance.setUpdateBy(applicantId);
        instance.setUpdateTime(now);
        instance.setDeleted(0);

        if (autoPass) {
            instance.setCurrentStep(0);
            instance.setTotalSteps(0);
            instance.setCurrentNodeName("免审直通");
            instance.setStatus(STATUS_APPROVED);
            instance.setFinishedAt(now);
            instanceMapper.insert(instance);

            approvalPort.submit(ApprovalCommand.builder()
                    .instanceId(instance.getInstanceId())
                    .stepNo(0)
                    .nodeName("发起申请")
                    .orgId(orgId)
                    .bizType(bizType)
                    .bizId(cmd.getBizId())
                    .bizNo(instance.getBizNo())
                    .bizTitle(instance.getBizTitle())
                    .fromStatus(cmd.getFromStatus())
                    .toStatus(STATUS_APPROVED)
                    .operatorId(applicantId)
                    .operatorName(applicantName)
                    .remark(StringUtils.hasText(cmd.getRemark()) ? cmd.getRemark() : "提交申请")
                    .build());

            approvalPort.approve(ApprovalCommand.builder()
                    .instanceId(instance.getInstanceId())
                    .stepNo(0)
                    .nodeName("免审直通")
                    .orgId(orgId)
                    .bizType(bizType)
                    .bizId(cmd.getBizId())
                    .bizNo(instance.getBizNo())
                    .bizTitle(instance.getBizTitle())
                    .fromStatus(STATUS_PENDING)
                    .toStatus(STATUS_APPROVED)
                    .operatorId(applicantId)
                    .operatorName(applicantName)
                    .remark("流程已配置为免审直通，系统自动通过")
                    .build());

            invokeCallback(bizType, cb -> cb.onApproved(orgId, cmd.getBizId(), applicantId, applicantName, "免审直通"));
            return instance;
        }

        ApprovalFlowNode first = nodes.get(0);
        instance.setCurrentStep(1);
        instance.setTotalSteps(nodes.size());
        instance.setCurrentNodeName(first.getNodeName());
        instance.setCurrentApproverType(first.getApproverType());
        instance.setCurrentApproverValue(first.getApproverValue());
        instance.setStatus(STATUS_PENDING);
        instanceMapper.insert(instance);

        approvalPort.submit(ApprovalCommand.builder()
                .instanceId(instance.getInstanceId())
                .stepNo(0)
                .nodeName("发起申请")
                .orgId(orgId)
                .bizType(bizType)
                .bizId(cmd.getBizId())
                .bizNo(instance.getBizNo())
                .bizTitle(instance.getBizTitle())
                .fromStatus(cmd.getFromStatus())
                .toStatus(STATUS_PENDING)
                .operatorId(applicantId)
                .operatorName(applicantName)
                .remark(StringUtils.hasText(cmd.getRemark()) ? cmd.getRemark() : "提交审批")
                .build());

        // 若首步配置为按角色或指定人员，补发站内通知，避免业务模块旧权限通知覆盖不到自定义审批人
        if (!"PERMISSION".equalsIgnoreCase(first.getApproverType())) {
            notifyStepApprovers(instance, first);
        }

        return instance;
    }

    /**
     * 审批通过指定实例的当前节点。
     *
     * @param instanceId 审批实例ID
     * @param remark     审批意见
     * @return 更新后的审批实例
     */
    @Transactional(rollbackFor = Exception.class)
    public ApprovalInstance approve(Long instanceId, String remark) {
        bizScope.assertLocalWrite();
        ApprovalInstance instance = requireInstance(instanceId);
        bizScope.assertWritable(instance.getOrgId());
        if (!STATUS_PENDING.equals(instance.getStatus())) {
            throw new ServiceException("当前审批单已办结或已撤回，无法重复审批");
        }
        if (!canCurrentUserApprove(instance)) {
            throw new AccessDeniedException("当前账号不在本审批节点的办理范围内");
        }

        List<ApprovalFlowNode> nodes = loadNodes(instance.getFlowId());
        ApprovalFlowNode currentNode = findNode(nodes, instance.getCurrentStep());
        if (currentNode != null && Objects.equals(currentNode.getPassOpinionRequired(), 1)
                && !StringUtils.hasText(remark)) {
            throw new ServiceException("当前节点要求填写审批意见");
        }

        Long operatorId = bizScope.userId();
        String operatorName = bizScope.userName();
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        String nodeName = StringUtils.hasText(instance.getCurrentNodeName())
                ? instance.getCurrentNodeName()
                : (currentNode != null ? currentNode.getNodeName() : "第" + instance.getCurrentStep() + "步");

        int currentStep = instance.getCurrentStep() == null ? 1 : instance.getCurrentStep();
        ApprovalFlowNode nextNode = nodes.stream()
                .filter(n -> n.getStepNo() > currentStep)
                .min(Comparator.comparingInt(ApprovalFlowNode::getStepNo))
                .orElse(null);

        boolean finished = (nextNode == null);
        String toStatus = finished ? STATUS_APPROVED : STATUS_PENDING;
        String finalRemark = StringUtils.hasText(remark) ? remark.strip() : "审批通过";

        // 原子抢占当前待审节点，防止并发/双击重复写留痕与重复触发业务回调
        com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ApprovalInstance> claim =
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ApprovalInstance>()
                        .eq(ApprovalInstance::getInstanceId, instance.getInstanceId())
                        .eq(ApprovalInstance::getStatus, STATUS_PENDING)
                        .eq(ApprovalInstance::getCurrentStep, currentStep)
                        .set(ApprovalInstance::getUpdateBy, operatorId)
                        .set(ApprovalInstance::getUpdateTime, now);
        if (finished) {
            claim.set(ApprovalInstance::getStatus, STATUS_APPROVED)
                    .set(ApprovalInstance::getFinishedAt, now);
        } else {
            claim.set(ApprovalInstance::getCurrentStep, nextNode.getStepNo())
                    .set(ApprovalInstance::getCurrentNodeName, nextNode.getNodeName())
                    .set(ApprovalInstance::getCurrentApproverType, nextNode.getApproverType())
                    .set(ApprovalInstance::getCurrentApproverValue, nextNode.getApproverValue());
        }
        if (instanceMapper.update(null, claim) != 1) {
            throw new ServiceException("该审批单状态已变更，请刷新重试");
        }

        approvalPort.approve(ApprovalCommand.builder()
                .instanceId(instance.getInstanceId())
                .stepNo(currentStep)
                .nodeName(nodeName)
                .orgId(instance.getOrgId())
                .bizType(instance.getBizType())
                .bizId(instance.getBizId())
                .bizNo(instance.getBizNo())
                .bizTitle(instance.getBizTitle())
                .fromStatus(STATUS_PENDING)
                .toStatus(toStatus)
                .operatorId(operatorId)
                .operatorName(operatorName)
                .remark(finalRemark)
                .build());

        if (finished) {
            instance.setStatus(STATUS_APPROVED);
            instance.setFinishedAt(now);
            instance.setUpdateBy(operatorId);
            instance.setUpdateTime(now);
            invokeCallback(instance.getBizType(),
                    cb -> cb.onApproved(instance.getOrgId(), instance.getBizId(), operatorId, operatorName, finalRemark));
        } else {
            instance.setCurrentStep(nextNode.getStepNo());
            instance.setCurrentNodeName(nextNode.getNodeName());
            instance.setCurrentApproverType(nextNode.getApproverType());
            instance.setCurrentApproverValue(nextNode.getApproverValue());
            instance.setUpdateBy(operatorId);
            instance.setUpdateTime(now);
            notifyStepApprovers(instance, nextNode);
        }
        return instance;
    }

    /**
     * 审批退回指定实例。
     *
     * @param instanceId 审批实例ID
     * @param remark     退回原因
     * @return 更新后的审批实例
     */
    @Transactional(rollbackFor = Exception.class)
    public ApprovalInstance reject(Long instanceId, String remark) {
        bizScope.assertLocalWrite();
        ApprovalInstance instance = requireInstance(instanceId);
        bizScope.assertWritable(instance.getOrgId());
        if (!STATUS_PENDING.equals(instance.getStatus())) {
            throw new ServiceException("当前审批单已办结或已撤回，无法退回");
        }
        if (!canCurrentUserApprove(instance)) {
            throw new AccessDeniedException("当前账号不在本审批节点的办理范围内");
        }

        List<ApprovalFlowNode> nodes = loadNodes(instance.getFlowId());
        ApprovalFlowNode currentNode = findNode(nodes, instance.getCurrentStep());
        boolean opinionRequired = currentNode == null || Objects.equals(currentNode.getRejectOpinionRequired(), 1);
        if (opinionRequired && !StringUtils.hasText(remark)) {
            throw new ServiceException("退回时必须填写原因");
        }

        Long operatorId = bizScope.userId();
        String operatorName = bizScope.userName();
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        String nodeName = StringUtils.hasText(instance.getCurrentNodeName())
                ? instance.getCurrentNodeName()
                : (currentNode != null ? currentNode.getNodeName() : "第" + instance.getCurrentStep() + "步");
        String reason = StringUtils.hasText(remark) ? remark.strip() : "审批退回";

        int claimed = instanceMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ApprovalInstance>()
                        .eq(ApprovalInstance::getInstanceId, instance.getInstanceId())
                        .eq(ApprovalInstance::getStatus, STATUS_PENDING)
                        .set(ApprovalInstance::getStatus, STATUS_REJECTED)
                        .set(ApprovalInstance::getFinishedAt, now)
                        .set(ApprovalInstance::getUpdateBy, operatorId)
                        .set(ApprovalInstance::getUpdateTime, now));
        if (claimed != 1) {
            throw new ServiceException("该审批单状态已变更，请刷新重试");
        }
        instance.setStatus(STATUS_REJECTED);
        instance.setFinishedAt(now);
        instance.setUpdateBy(operatorId);
        instance.setUpdateTime(now);

        approvalPort.reject(ApprovalCommand.builder()
                .instanceId(instance.getInstanceId())
                .stepNo(instance.getCurrentStep())
                .nodeName(nodeName)
                .orgId(instance.getOrgId())
                .bizType(instance.getBizType())
                .bizId(instance.getBizId())
                .bizNo(instance.getBizNo())
                .bizTitle(instance.getBizTitle())
                .fromStatus(STATUS_PENDING)
                .toStatus(STATUS_REJECTED)
                .operatorId(operatorId)
                .operatorName(operatorName)
                .remark(reason)
                .build());

        invokeCallback(instance.getBizType(),
                cb -> cb.onRejected(instance.getOrgId(), instance.getBizId(), operatorId, operatorName, reason));
        return instance;
    }

    /**
     * 申请人撤回待审实例。
     *
     * @param instanceId 审批实例ID
     * @param remark     撤回说明
     * @return 更新后的审批实例
     */
    @Transactional(rollbackFor = Exception.class)
    public ApprovalInstance withdraw(Long instanceId, String remark) {
        bizScope.assertLocalWrite();
        ApprovalInstance instance = requireInstance(instanceId);
        Long operatorId = bizScope.userId();
        boolean isApplicant = Objects.equals(instance.getApplicantId(), operatorId);
        if (!isApplicant && !bizScope.isPlatformAdmin()) {
            throw new AccessDeniedException("仅发起人本人可撤回该审批");
        }
        // 跨机构调拨申请的审批实例归属调出机构，允许调入机构的原发起人撤回；非发起人仍校验本级机构写权限
        if (!isApplicant) {
            bizScope.assertWritable(instance.getOrgId());
        }
        if (!STATUS_PENDING.equals(instance.getStatus())) {
            throw new ServiceException("仅审批中的单据支持撤回");
        }
        ApprovalFlowDef flow = instance.getFlowId() != null && instance.getFlowId() > 0
                ? flowDefMapper.selectById(instance.getFlowId()) : null;
        if (flow != null && !Objects.equals(flow.getAllowWithdraw(), 1)) {
            throw new ServiceException("当前流程配置不允许撤回");
        }

        String operatorName = bizScope.userName();
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        String reason = StringUtils.hasText(remark) ? remark.strip() : "申请人撤回";

        int claimed = instanceMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ApprovalInstance>()
                        .eq(ApprovalInstance::getInstanceId, instance.getInstanceId())
                        .eq(ApprovalInstance::getStatus, STATUS_PENDING)
                        .set(ApprovalInstance::getStatus, STATUS_WITHDRAWN)
                        .set(ApprovalInstance::getFinishedAt, now)
                        .set(ApprovalInstance::getUpdateBy, operatorId)
                        .set(ApprovalInstance::getUpdateTime, now));
        if (claimed != 1) {
            throw new ServiceException("该审批单状态已变更，请刷新重试");
        }
        instance.setStatus(STATUS_WITHDRAWN);
        instance.setFinishedAt(now);
        instance.setUpdateBy(operatorId);
        instance.setUpdateTime(now);

        approvalPort.withdraw(ApprovalCommand.builder()
                .instanceId(instance.getInstanceId())
                .stepNo(instance.getCurrentStep())
                .nodeName("申请人撤回")
                .orgId(instance.getOrgId())
                .bizType(instance.getBizType())
                .bizId(instance.getBizId())
                .bizNo(instance.getBizNo())
                .bizTitle(instance.getBizTitle())
                .fromStatus(STATUS_PENDING)
                .toStatus(STATUS_WITHDRAWN)
                .operatorId(operatorId)
                .operatorName(operatorName)
                .remark(reason)
                .build());

        invokeCallback(instance.getBizType(),
                cb -> cb.onWithdrawn(instance.getOrgId(), instance.getBizId(), operatorId, operatorName, reason));
        return instance;
    }

    /**
     * 判断指定业务单据是否存在进行中的审批实例。
     */
    public boolean hasPendingInstance(String bizType, Long bizId) {
        return findPendingByBiz(bizType, bizId) != null;
    }

    /**
     * 按业务单据定位当前待审实例并执行通过（供各业务模块旧接口委托复用）。
     */
    @Transactional(rollbackFor = Exception.class)
    public ApprovalInstance approveByBiz(String bizType, Long bizId, String remark) {
        ApprovalInstance pending = findPendingByBiz(bizType, bizId);
        if (pending == null) {
            return null;
        }
        return approve(pending.getInstanceId(), remark);
    }

    /**
     * 按业务单据定位当前待审实例并执行退回（供各业务模块旧接口委托复用）。
     */
    @Transactional(rollbackFor = Exception.class)
    public ApprovalInstance rejectByBiz(String bizType, Long bizId, String remark) {
        ApprovalInstance pending = findPendingByBiz(bizType, bizId);
        if (pending == null) {
            return null;
        }
        return reject(pending.getInstanceId(), remark);
    }

    /**
     * 业务单据撤销或删除时同步取消进行中的审批实例。
     */
    @Transactional(rollbackFor = Exception.class)
    public void cancelByBiz(String bizType, Long bizId, String remark) {
        ApprovalInstance pending = findPendingByBiz(bizType, bizId);
        if (pending == null) {
            return;
        }
        Long operatorId = bizScope.userId();
        String operatorName = bizScope.userName();
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        pending.setStatus(STATUS_CANCELLED);
        pending.setFinishedAt(now);
        pending.setUpdateBy(operatorId);
        pending.setUpdateTime(now);
        instanceMapper.updateById(pending);

        approvalPort.cancel(ApprovalCommand.builder()
                .instanceId(pending.getInstanceId())
                .stepNo(pending.getCurrentStep())
                .nodeName("业务作废")
                .orgId(pending.getOrgId())
                .bizType(pending.getBizType())
                .bizId(pending.getBizId())
                .bizNo(pending.getBizNo())
                .bizTitle(pending.getBizTitle())
                .fromStatus(STATUS_PENDING)
                .toStatus(STATUS_CANCELLED)
                .operatorId(operatorId)
                .operatorName(operatorName)
                .remark(StringUtils.hasText(remark) ? remark.strip() : "业务单据撤销")
                .build());
    }

    // ==================== 三、审批中心查询 ====================

    /**
     * 分页查询审批中心列表。
     *
     * @param scope   TODO=待我审批 / MINE=我发起的 / DONE=我已审批 / ALL=全部
     * @param bizType 业务类型过滤（可空）
     * @param status  状态过滤（可空）
     * @param keyword 单号/标题/发起人关键字（可空）
     * @param page    页码（从1起）
     * @param size    页大小
     * @return 分页结果（附带 todoCount 和 readOnly）
     */
    public Map<String, Object> pageInstances(String scope, String bizType, String status,
                                             String keyword, int page, int size) {
        String normalizedScope = StringUtils.hasText(scope) ? scope.trim().toUpperCase(Locale.ROOT) : "TODO";
        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        Long currentOrgId = bizScope.currentOrgId();
        List<Long> readableOrgIds = bizScope.readableOrgIds();
        Long currentUserId = bizScope.userId();
        Set<String> userRoleCodes = loadCurrentUserRoleCodes();

        // 计算全局待办红点数：含下级监管或切换到下级单位只读视图直接清零，归属机构本级视图只统计我可审批的 PENDING 实例
        long todoCount = 0;
        boolean readOnly = isReadOnlyView();
        if (!readOnly) {
            List<ApprovalInstance> localPending = instanceMapper.selectList(new LambdaQueryWrapper<ApprovalInstance>()
                    .eq(ApprovalInstance::getOrgId, currentOrgId)
                    .eq(ApprovalInstance::getStatus, STATUS_PENDING)
                    .orderByDesc(ApprovalInstance::getCreateTime));
            todoCount = localPending.stream()
                    .filter(inst -> canApproveWithRoles(inst, currentUserId, userRoleCodes))
                    .count();
        }

        LambdaQueryWrapper<ApprovalInstance> wrapper = new LambdaQueryWrapper<ApprovalInstance>()
                .orderByDesc(ApprovalInstance::getUpdateTime)
                .orderByDesc(ApprovalInstance::getInstanceId);

        if ("TODO".equals(normalizedScope)) {
            if (readOnly) {
                return emptyPage(safePage, safeSize, 0L, true);
            }
            wrapper.eq(ApprovalInstance::getOrgId, currentOrgId)
                    .eq(ApprovalInstance::getStatus, STATUS_PENDING);
        } else if ("MINE".equals(normalizedScope)) {
            // 跨机构调拨审批实例挂在调出机构名下，发起人在调入机构查看「我发起的」时也必须可见
            wrapper.eq(ApprovalInstance::getApplicantId, currentUserId)
                    .and(w -> w.in(ApprovalInstance::getOrgId, readableOrgIds)
                            .or().eq(ApprovalInstance::getBizType, "STOCK_TRANSFER"));
        } else if ("DONE".equals(normalizedScope)) {
            List<Long> handledInstanceIds = jdbc.queryForList(
                    "SELECT DISTINCT instance_id FROM emg_approval_record " +
                            "WHERE instance_id IS NOT NULL AND operator_id = :uid " +
                            "AND action IN ('APPROVE', 'REJECT')",
                    Map.of("uid", currentUserId), Long.class);
            if (handledInstanceIds.isEmpty()) {
                return emptyPage(safePage, safeSize, todoCount, readOnly);
            }
            wrapper.in(ApprovalInstance::getOrgId, readableOrgIds)
                    .in(ApprovalInstance::getInstanceId, handledInstanceIds);
        } else {
            wrapper.in(ApprovalInstance::getOrgId, readableOrgIds);
        }

        if (StringUtils.hasText(bizType)) {
            wrapper.eq(ApprovalInstance::getBizType, normalizeBizType(bizType));
        }
        if (StringUtils.hasText(status) && !"TODO".equals(normalizedScope)) {
            wrapper.eq(ApprovalInstance::getStatus, status.trim().toUpperCase(Locale.ROOT));
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(ApprovalInstance::getBizNo, kw)
                    .or().like(ApprovalInstance::getBizTitle, kw)
                    .or().like(ApprovalInstance::getApplicantName, kw));
        }

        List<ApprovalInstance> matched = instanceMapper.selectList(wrapper);
        if ("TODO".equals(normalizedScope)) {
            matched = matched.stream()
                    .filter(inst -> canApproveWithRoles(inst, currentUserId, userRoleCodes))
                    .toList();
        } else if ("ALL".equals(normalizedScope)) {
            matched = matched.stream()
                    .filter(inst -> canViewInAllScope(inst, currentUserId, userRoleCodes))
                    .toList();
        }

        int total = matched.size();
        int from = Math.min((safePage - 1) * safeSize, total);
        int to = Math.min(from + safeSize, total);
        List<ApprovalInstance> pageSlice = matched.subList(from, to);

        Map<Long, String> orgNameMap = batchOrgNames(pageSlice);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ApprovalInstance inst : pageSlice) {
            rows.add(toInstanceListRow(inst, currentUserId, userRoleCodes, orgNameMap, readOnly));
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("records", rows);
        res.put("total", total);
        res.put("page", safePage);
        res.put("size", safeSize);
        res.put("todoCount", todoCount);
        res.put("readOnly", readOnly);
        return res;
    }

    /**
     * 查询当前用户在归属机构本级视图下的待审批数量（供侧边栏角标轻量轮询/刷新）。
     * 含下级监管或切换到下级单位只读视角下不显示可办红点，返回 0。
     */
    public Map<String, Object> todoCount() {
        boolean readOnly = isReadOnlyView();
        if (readOnly) {
            return Map.of("count", 0L, "readOnly", true);
        }
        Long currentOrgId = bizScope.currentOrgId();
        Long currentUserId = bizScope.userId();
        Set<String> userRoleCodes = loadCurrentUserRoleCodes();
        List<ApprovalInstance> localPending = instanceMapper.selectList(new LambdaQueryWrapper<ApprovalInstance>()
                .eq(ApprovalInstance::getOrgId, currentOrgId)
                .eq(ApprovalInstance::getStatus, STATUS_PENDING));
        long count = localPending.stream()
                .filter(inst -> canApproveWithRoles(inst, currentUserId, userRoleCodes))
                .count();
        return Map.of("count", count, "readOnly", false);
    }

    /**
     * 查询审批实例完整详情（含流程节点进度、审批记录、当前用户可执行动作标记）。
     *
     * @param instanceId 实例ID
     * @return 详情对象
     */
    public Map<String, Object> detailInstance(Long instanceId) {
        ApprovalInstance instance = requireInstance(instanceId);
        assertInstanceReadable(instance);
        return buildInstanceDetail(instance);
    }

    /**
     * 按业务类型与业务主键查询最新一条审批实例详情（用于业务详情抽屉内嵌进度条）。
     *
     * @param bizType 业务类型
     * @param bizId   业务ID
     * @return 实例详情，无实例时返回包含空 instance 与历史 records 的结构
     */
    public Map<String, Object> latestByBiz(String bizType, Long bizId) {
        String normalizedType = normalizeBizType(bizType);
        ApprovalInstance latest = instanceMapper.selectOne(new LambdaQueryWrapper<ApprovalInstance>()
                .eq(ApprovalInstance::getBizType, normalizedType)
                .eq(ApprovalInstance::getBizId, bizId)
                .orderByDesc(ApprovalInstance::getInstanceId)
                .last("LIMIT 1"));
        if (latest == null) {
            List<ApprovalRecord> records = approvalPort.history(normalizedType, bizId);
            if (!records.isEmpty()) {
                List<Long> readable = bizScope.readableOrgIds();
                boolean allowed = records.stream().map(ApprovalRecord::getOrgId)
                        .filter(Objects::nonNull).allMatch(readable::contains)
                        || canViewByPolicy(normalizedType, bizId);
                if (!allowed) {
                    throw new AccessDeniedException("无权访问该审批记录");
                }
            }
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("instance", null);
            empty.put("nodes", List.of());
            empty.put("records", records);
            empty.put("canApprove", false);
            empty.put("canReject", false);
            empty.put("canWithdraw", false);
            empty.put("passOpinionRequired", false);
            empty.put("rejectOpinionRequired", true);
            empty.put("isFinalStep", true);
            empty.put("summaryFields", List.of());
            empty.put("readOnly", isReadOnlyView());
            return empty;
        }
        assertInstanceReadable(latest);
        return buildInstanceDetail(latest);
    }

    // ==================== 内部工具方法 ====================

    private Map<String, Object> buildInstanceDetail(ApprovalInstance instance) {
        ApprovalFlowDef flow = instance.getFlowId() != null && instance.getFlowId() > 0
                ? flowDefMapper.selectById(instance.getFlowId()) : null;
        List<ApprovalFlowNode> flowNodes = instance.getFlowId() != null && instance.getFlowId() > 0
                ? loadNodes(instance.getFlowId()) : List.of();
        List<ApprovalRecord> records = approvalPort.history(instance.getBizType(), instance.getBizId());

        Map<String, String> labelCache = buildApproverLabelCache(instance.getOrgId());
        Long currentUserId = bizScope.userId();
        Set<String> userRoleCodes = loadCurrentUserRoleCodes();
        boolean readOnly = isReadOnlyView();
        boolean isPending = STATUS_PENDING.equals(instance.getStatus());
        boolean canApprove = !readOnly && isPending && canApproveWithRoles(instance, currentUserId, userRoleCodes);
        boolean allowWithdraw = flow == null || Objects.equals(flow.getAllowWithdraw(), 1);
        boolean canWithdraw = !readOnly && isPending && allowWithdraw
                && (Objects.equals(instance.getApplicantId(), currentUserId)
                || (bizScope.isPlatformAdmin() && Objects.equals(instance.getOrgId(), bizScope.currentOrgId())));

        ApprovalFlowNode currentNode = findNode(flowNodes, instance.getCurrentStep());
        boolean passReq = currentNode != null && Objects.equals(currentNode.getPassOpinionRequired(), 1);
        boolean rejectReq = currentNode == null || Objects.equals(currentNode.getRejectOpinionRequired(), 1);

        // 构造每步审批人/意见快照
        Map<Integer, ApprovalRecord> stepRecordMap = new HashMap<>();
        for (ApprovalRecord r : records) {
            if (Objects.equals(r.getInstanceId(), instance.getInstanceId())
                    && r.getStepNo() != null && r.getStepNo() > 0) {
                stepRecordMap.put(r.getStepNo(), r);
            }
        }

        List<Map<String, Object>> nodeViews = new ArrayList<>();
        for (ApprovalFlowNode n : flowNodes) {
            Map<String, Object> nv = toNodeView(n, labelCache);
            String state;
            if (STATUS_APPROVED.equals(instance.getStatus())) {
                state = "DONE";
            } else if (STATUS_REJECTED.equals(instance.getStatus())) {
                if (instance.getCurrentStep() != null && n.getStepNo() < instance.getCurrentStep()) {
                    state = "DONE";
                } else if (Objects.equals(n.getStepNo(), instance.getCurrentStep())) {
                    state = "REJECTED";
                } else {
                    state = "WAIT";
                }
            } else if (STATUS_PENDING.equals(instance.getStatus())) {
                if (instance.getCurrentStep() != null && n.getStepNo() < instance.getCurrentStep()) {
                    state = "DONE";
                } else if (Objects.equals(n.getStepNo(), instance.getCurrentStep())) {
                    state = "CURRENT";
                } else {
                    state = "WAIT";
                }
            } else {
                state = "WAIT";
            }
            nv.put("state", state);
            ApprovalRecord stepRec = stepRecordMap.get(n.getStepNo());
            if (stepRec != null) {
                nv.put("operatorName", stepRec.getOperatorName());
                nv.put("action", stepRec.getAction());
                nv.put("remark", stepRec.getRemark());
                nv.put("operateTime", stepRec.getCreateTime());
            }
            nodeViews.add(nv);
        }

        Map<Long, String> orgNameMap = batchOrgNames(List.of(instance));
        Map<String, Object> instView = toInstanceListRow(instance, currentUserId, userRoleCodes, orgNameMap, readOnly);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("instance", instView);
        if (flow == null) {
            res.put("flow", null);
        } else {
            Map<String, Object> flowView = new LinkedHashMap<>();
            flowView.put("flowId", flow.getFlowId());
            flowView.put("flowName", flow.getFlowName() == null ? "" : flow.getFlowName());
            flowView.put("moduleName", flow.getModuleName() == null ? "" : flow.getModuleName());
            flowView.put("enabled", flow.getEnabled() == null ? 0 : flow.getEnabled());
            flowView.put("allowWithdraw", flow.getAllowWithdraw() == null ? 1 : flow.getAllowWithdraw());
            res.put("flow", flowView);
        }
        res.put("nodes", nodeViews);
        res.put("records", records);
        int effectiveTotalSteps = !flowNodes.isEmpty()
                ? flowNodes.size()
                : (instance.getTotalSteps() == null ? 0 : instance.getTotalSteps());
        boolean isFinalStep = isPending
                && (effectiveTotalSteps <= 1
                || (instance.getCurrentStep() != null && instance.getCurrentStep() >= effectiveTotalSteps));
        res.put("canApprove", canApprove);
        res.put("canReject", canApprove);
        res.put("canWithdraw", canWithdraw);
        res.put("passOpinionRequired", passReq);
        res.put("rejectOpinionRequired", rejectReq);
        res.put("isFinalStep", isFinalStep);
        res.put("summaryFields", loadSummaryFields(instance.getBizType(), instance.getOrgId(), instance.getBizId()));
        res.put("readOnly", readOnly);
        return res;
    }

    private List<ApprovalLifecycleCallback.SummaryField> loadSummaryFields(String bizType, Long orgId, Long bizId) {
        if (!StringUtils.hasText(bizType) || bizId == null || callbacksProvider == null) {
            return List.of();
        }
        Iterator<ApprovalLifecycleCallback> it = callbacksProvider.iterator();
        if (it == null) {
            return List.of();
        }
        while (it.hasNext()) {
            ApprovalLifecycleCallback cb = it.next();
            if (cb != null && bizType.equalsIgnoreCase(cb.bizType())) {
                try {
                    List<ApprovalLifecycleCallback.SummaryField> raw = cb.summaryFields(orgId, bizId);
                    if (raw == null || raw.isEmpty()) {
                        return List.of();
                    }
                    return raw.stream()
                            .filter(f -> f != null && StringUtils.hasText(f.label()) && StringUtils.hasText(f.value()))
                            .toList();
                } catch (Exception ex) {
                    log.warn("读取业务 {}#{} 审批摘要失败: {}", bizType, bizId, ex.getMessage());
                    return List.of();
                }
            }
        }
        return List.of();
    }

    private Map<String, Object> toInstanceListRow(ApprovalInstance inst, Long currentUserId, Set<String> roleCodes,
                                                  Map<Long, String> orgNameMap, boolean readOnly) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("instanceId", inst.getInstanceId());
        row.put("orgId", inst.getOrgId());
        row.put("orgName", orgNameMap.getOrDefault(inst.getOrgId(), ""));
        row.put("flowId", inst.getFlowId());
        row.put("bizType", inst.getBizType());
        row.put("bizTypeName", BIZ_TYPE_LABELS.getOrDefault(inst.getBizType(), inst.getBizType()));
        row.put("bizId", inst.getBizId());
        row.put("bizNo", inst.getBizNo());
        row.put("bizTitle", inst.getBizTitle());
        row.put("applicantId", inst.getApplicantId());
        row.put("applicantName", inst.getApplicantName());
        row.put("currentStep", inst.getCurrentStep());
        row.put("totalSteps", inst.getTotalSteps());
        row.put("currentNodeName", inst.getCurrentNodeName());
        row.put("status", inst.getStatus());
        row.put("routePath", inst.getRoutePath());
        row.put("createTime", inst.getCreateTime());
        row.put("updateTime", inst.getUpdateTime());
        row.put("finishedAt", inst.getFinishedAt());
        boolean canHandle = !readOnly
                && STATUS_PENDING.equals(inst.getStatus())
                && canApproveWithRoles(inst, currentUserId, roleCodes);
        row.put("canApprove", canHandle);
        return row;
    }

    private Map<String, Object> toNodeView(ApprovalFlowNode n, Map<String, String> labelCache) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nodeId", n.getNodeId());
        m.put("stepNo", n.getStepNo());
        m.put("nodeName", n.getNodeName());
        m.put("approverType", n.getApproverType());
        m.put("approverValue", n.getApproverValue());
        String key = n.getApproverType() + ":" + n.getApproverValue();
        m.put("approverLabel", labelCache.getOrDefault(key, n.getApproverValue()));
        m.put("passOpinionRequired", n.getPassOpinionRequired());
        m.put("rejectOpinionRequired", n.getRejectOpinionRequired());
        return m;
    }

    private Map<String, String> buildApproverLabelCache(Long orgId) {
        Map<String, String> cache = new HashMap<>();
        for (Map<String, Object> r : jdbc.queryForList(
                "SELECT role_code, role_name FROM sys_role WHERE org_id = :orgId AND deleted = 0",
                Map.of("orgId", orgId))) {
            cache.put("ROLE:" + r.get("role_code"), String.valueOf(r.get("role_name")));
        }
        for (Map<String, Object> u : jdbc.queryForList(
                "SELECT user_id, nick_name FROM sys_user WHERE org_id = :orgId AND deleted = 0",
                Map.of("orgId", orgId))) {
            cache.put("USER:" + u.get("user_id"), String.valueOf(u.get("nick_name")));
        }
        for (Map<String, Object> p : jdbc.queryForList(
                "SELECT m.perms, MIN(COALESCE(o.menu_name, m.menu_name)) AS menu_name FROM sys_menu m " +
                        "LEFT JOIN sys_org_menu_override o ON o.menu_id = m.menu_id AND o.org_id = :orgId " +
                        "WHERE m.deleted = 0 AND m.perms IS NOT NULL AND m.perms <> '' GROUP BY m.perms",
                Map.of("orgId", orgId))) {
            String perms = p.get("perms") == null ? "" : String.valueOf(p.get("perms"));
            String menuName = p.get("menu_name") == null ? "" : String.valueOf(p.get("menu_name")).strip();
            cache.put("PERMISSION:" + perms, StringUtils.hasText(menuName) ? menuName : perms);
        }
        return cache;
    }

    private String extractDefaultPermission(List<ApprovalFlowNode> nodes) {
        if (nodes == null || nodes.isEmpty()) {
            return null;
        }
        return nodes.stream()
                .filter(n -> "PERMISSION".equalsIgnoreCase(n.getApproverType()) && StringUtils.hasText(n.getApproverValue()))
                .map(n -> n.getApproverValue().strip())
                .findFirst()
                .orElse(null);
    }

    private boolean canCurrentUserApprove(ApprovalInstance instance) {
        return canApproveWithRoles(instance, bizScope.userId(), loadCurrentUserRoleCodes());
    }

    private boolean canApproveWithRoles(ApprovalInstance instance, Long currentUserId, Set<String> roleCodes) {
        if (instance == null || !STATUS_PENDING.equals(instance.getStatus())) {
            return false;
        }
        // 本级只审批本级：上级绝不越权审批下级单据
        if (!Objects.equals(instance.getOrgId(), bizScope.currentOrgId())) {
            return false;
        }
        if (bizScope.isPlatformAdmin()) {
            return true;
        }
        String type = instance.getCurrentApproverType();
        String val = instance.getCurrentApproverValue();
        if (!StringUtils.hasText(type) || !StringUtils.hasText(val)) {
            return false;
        }
        return switch (type.toUpperCase(Locale.ROOT)) {
            case "PERMISSION" -> bizScope.hasPermission(val);
            case "ROLE" -> roleCodes.contains(val);
            case "USER" -> Objects.equals(String.valueOf(currentUserId), val);
            default -> false;
        };
    }

    private void assertInstanceReadable(ApprovalInstance instance) {
        if (instance == null) {
            throw new ServiceException("审批实例不存在");
        }
        Long currentUserId = bizScope.userId();
        if (Objects.equals(instance.getApplicantId(), currentUserId)) {
            return;
        }
        if (canViewByPolicy(instance.getBizType(), instance.getBizId())) {
            return;
        }
        if (bizScope.readableOrgIds().contains(instance.getOrgId())) {
            Set<String> roleCodes = loadCurrentUserRoleCodes();
            if (canViewInAllScope(instance, currentUserId, roleCodes)) {
                return;
            }
            boolean operated = recordMapper.selectCount(new LambdaQueryWrapper<ApprovalRecord>()
                    .eq(ApprovalRecord::getInstanceId, instance.getInstanceId())
                    .eq(ApprovalRecord::getOperatorId, currentUserId)) > 0;
            if (operated) {
                return;
            }
        }
        throw new AccessDeniedException("无权访问该审批记录");
    }

    private boolean canViewByPolicy(String bizType, Long bizId) {
        if (accessPolicies == null || accessPolicies.isEmpty() || bizId == null) {
            return false;
        }
        for (ApprovalAccessPolicy policy : accessPolicies) {
            if (policy != null && policy.supports(bizType) && policy.canView(bizId, bizScope)) {
                return true;
            }
        }
        return false;
    }

    private boolean canViewInAllScope(ApprovalInstance inst, Long currentUserId, Set<String> roleCodes) {
        if (bizScope.isPlatformAdmin() || bizScope.hasPermission("emg:config:approval:edit")
                || bizScope.includeChildren()) {
            return true;
        }
        if (Objects.equals(inst.getApplicantId(), currentUserId)
                || canApproveWithRoles(inst, currentUserId, roleCodes)) {
            return true;
        }
        // 考勤请假/加班申请涉及个人隐私，非审批人/管理员在「全部记录」中不展示他人考勤申请
        if ("ATTENDANCE_APP".equals(inst.getBizType())) {
            return bizScope.hasPermission("emg:duty:attendance:approve");
        }
        return true;
    }

    private Map<Long, String> batchOrgNames(List<ApprovalInstance> instances) {
        if (instances == null || instances.isEmpty()) {
            return Map.of();
        }
        List<Long> orgIds = instances.stream()
                .map(ApprovalInstance::getOrgId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (orgIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> map = new HashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT org_id, org_name FROM sys_org WHERE org_id IN (:ids)",
                Map.of("ids", orgIds))) {
            Object idObj = row.get("org_id");
            Object nameObj = row.get("org_name");
            if (idObj instanceof Number num) {
                map.put(num.longValue(), nameObj == null ? "" : String.valueOf(nameObj));
            }
        }
        return map;
    }

    private void validateOrgUser(Long orgId, String rawUserId, int stepNo) {
        long uid;
        try {
            uid = Long.parseLong(rawUserId);
        } catch (NumberFormatException ex) {
            throw new ServiceException("第 " + stepNo + " 步指定的审批人员ID无效");
        }
        Integer cnt = jdbc.queryForObject(
                "SELECT COUNT(1) FROM sys_user WHERE user_id = :uid AND org_id = :orgId AND deleted = 0 AND status = 1",
                Map.of("uid", uid, "orgId", orgId), Integer.class);
        if (cnt == null || cnt <= 0) {
            throw new ServiceException("第 " + stepNo + " 步指定的审批人员不存在或不属于当前机构");
        }
    }

    private void validateOrgRole(Long orgId, String roleCode, int stepNo) {
        Integer cnt = jdbc.queryForObject(
                "SELECT COUNT(1) FROM sys_role WHERE org_id = :orgId AND role_code = :roleCode AND deleted = 0 AND status = 1",
                Map.of("orgId", orgId, "roleCode", roleCode), Integer.class);
        if (cnt == null || cnt <= 0) {
            throw new ServiceException("第 " + stepNo + " 步指定的审批角色不存在或不属于当前机构");
        }
    }

    private void validateOrgPermission(Long orgId, String perms, int stepNo) {
        Integer cnt = jdbc.queryForObject(
                "SELECT COUNT(1) FROM sys_menu m " +
                        "LEFT JOIN sys_org_menu_override o ON o.menu_id = m.menu_id AND o.org_id = :orgId " +
                        "WHERE m.deleted = 0 AND COALESCE(o.status, m.status) = 1 AND m.perms = :perms",
                Map.of("orgId", orgId, "perms", perms), Integer.class);
        if (cnt == null || cnt <= 0) {
            throw new ServiceException("第 " + stepNo + " 步指定的审批权限不存在或在当前机构已停用");
        }
    }

    /**
     * 流程编辑或恢复默认时同步在途 PENDING 实例，避免删除旧节点后出现步骤条空白、总步数错位或孤立 flowId。
     */
    private void syncPendingInstances(Long orgId, String bizType, Long oldFlowId, Long newFlowId,
                                      List<ApprovalFlowNode> newNodes, LocalDateTime now) {
        List<ApprovalInstance> pendings = instanceMapper.selectList(new LambdaQueryWrapper<ApprovalInstance>()
                .eq(ApprovalInstance::getOrgId, orgId)
                .eq(ApprovalInstance::getBizType, bizType)
                .eq(ApprovalInstance::getFlowId, oldFlowId)
                .eq(ApprovalInstance::getStatus, STATUS_PENDING));
        if (pendings.isEmpty()) {
            return;
        }
        for (ApprovalInstance inst : pendings) {
            com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ApprovalInstance> up =
                    new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ApprovalInstance>()
                            .eq(ApprovalInstance::getInstanceId, inst.getInstanceId())
                            .eq(ApprovalInstance::getStatus, STATUS_PENDING)
                            .set(ApprovalInstance::getFlowId, newFlowId)
                            .set(ApprovalInstance::getUpdateTime, now);
            if (newNodes != null && !newNodes.isEmpty()) {
                int step = inst.getCurrentStep() == null || inst.getCurrentStep() < 1 ? 1 : inst.getCurrentStep();
                int clampedStep = Math.min(step, newNodes.size());
                ApprovalFlowNode matched = findNode(newNodes, clampedStep);
                if (matched == null) {
                    matched = newNodes.get(clampedStep - 1);
                }
                up.set(ApprovalInstance::getCurrentStep, matched.getStepNo())
                        .set(ApprovalInstance::getTotalSteps, newNodes.size())
                        .set(ApprovalInstance::getCurrentNodeName, matched.getNodeName())
                        .set(ApprovalInstance::getCurrentApproverType, matched.getApproverType())
                        .set(ApprovalInstance::getCurrentApproverValue, matched.getApproverValue());
            }
            instanceMapper.update(null, up);
        }
    }

    /**
     * 审批进入待审节点时，按该节点配置的 PERMISSION/ROLE/USER 向当前机构办理人推送站内信提醒。
     */
    private void notifyStepApprovers(ApprovalInstance instance, ApprovalFlowNode node) {
        if (noticeService == null || instance == null || node == null || instance.getOrgId() == null) {
            return;
        }
        try {
            List<Long> receivers = resolveNodeApproverUserIds(
                    instance.getOrgId(), node.getApproverType(), node.getApproverValue());
            if (receivers.isEmpty()) {
                return;
            }
            String bizLabel = BIZ_TYPE_LABELS.getOrDefault(instance.getBizType(), instance.getBizType());
            String title = bizLabel + "待您审批";
            String content = String.format("「%s」（%s）已到达第 %d/%d 步【%s】，请及时办理。",
                    instance.getBizTitle(),
                    StringUtils.hasText(instance.getBizNo()) ? instance.getBizNo() : "#" + instance.getBizId(),
                    node.getStepNo(),
                    Math.max(1, instance.getTotalSteps() == null ? 1 : instance.getTotalSteps()),
                    node.getNodeName());
            String path = "/approval?instanceId=" + instance.getInstanceId();
            noticeService.push(NoticeMessage.builder()
                    .orgId(instance.getOrgId())
                    .sceneCode("APPROVAL_STEP")
                    .title(title)
                    .content(content)
                    .bizType(instance.getBizType())
                    .bizId(instance.getBizId())
                    .bizPath(path)
                    .dedupKey("APPROVAL_STEP:" + instance.getInstanceId() + ":" + node.getStepNo())
                    .receiverIds(receivers)
                    .build());
        } catch (Exception ex) {
            log.warn("推送审批节点站内信失败，不影响主流程: instanceId={}, step={}",
                    instance.getInstanceId(), node.getStepNo(), ex);
        }
    }

    private List<Long> resolveNodeApproverUserIds(Long orgId, String approverType, String approverValue) {
        if (orgId == null || !StringUtils.hasText(approverType) || !StringUtils.hasText(approverValue)) {
            return List.of();
        }
        return switch (approverType.trim().toUpperCase(Locale.ROOT)) {
            case "PERMISSION" -> noticeService == null ? List.of() : noticeService.receiversByPermission(orgId, approverValue.trim());
            case "ROLE" -> jdbc.queryForList(
                    "SELECT DISTINCT u.user_id FROM sys_user u " +
                            "JOIN sys_user_role ur ON ur.user_id = u.user_id " +
                            "JOIN sys_role r ON r.role_id = ur.role_id AND r.org_id = :orgId AND r.deleted = 0 AND r.status = 1 " +
                            "WHERE u.org_id = :orgId AND u.deleted = 0 AND u.status = 1 AND r.role_code = :roleCode",
                    Map.of("orgId", orgId, "roleCode", approverValue.trim()), Long.class);
            case "USER" -> {
                try {
                    long uid = Long.parseLong(approverValue.trim());
                    yield jdbc.queryForList(
                            "SELECT user_id FROM sys_user WHERE user_id = :uid AND org_id = :orgId AND deleted = 0 AND status = 1",
                            Map.of("uid", uid, "orgId", orgId), Long.class);
                } catch (NumberFormatException ex) {
                    yield List.of();
                }
            }
            default -> List.of();
        };
    }

    private Set<String> loadCurrentUserRoleCodes() {
        List<String> codes = userRoleMapper.selectRoleCodesByUserId(bizScope.userId());
        return codes == null ? Set.of() : Set.copyOf(codes);
    }

    private ApprovalFlowDef resolveEffectiveFlow(Long orgId, String bizType) {
        ApprovalFlowDef orgFlow = flowDefMapper.selectOne(new LambdaQueryWrapper<ApprovalFlowDef>()
                .eq(ApprovalFlowDef::getOrgId, orgId)
                .eq(ApprovalFlowDef::getBizType, bizType));
        if (orgFlow != null) {
            return orgFlow;
        }
        return flowDefMapper.selectOne(new LambdaQueryWrapper<ApprovalFlowDef>()
                .eq(ApprovalFlowDef::getOrgId, PLATFORM_DEFAULT_ORG_ID)
                .eq(ApprovalFlowDef::getBizType, bizType));
    }

    private List<ApprovalFlowNode> loadNodes(Long flowId) {
        if (flowId == null || flowId <= 0) {
            return List.of();
        }
        return flowNodeMapper.selectList(new LambdaQueryWrapper<ApprovalFlowNode>()
                .eq(ApprovalFlowNode::getFlowId, flowId)
                .orderByAsc(ApprovalFlowNode::getStepNo));
    }

    private Map<Long, List<ApprovalFlowNode>> loadNodesByFlowIds(List<Long> flowIds) {
        if (flowIds == null || flowIds.isEmpty()) {
            return Map.of();
        }
        List<ApprovalFlowNode> all = flowNodeMapper.selectList(new LambdaQueryWrapper<ApprovalFlowNode>()
                .in(ApprovalFlowNode::getFlowId, flowIds)
                .orderByAsc(ApprovalFlowNode::getStepNo));
        return all.stream().collect(Collectors.groupingBy(ApprovalFlowNode::getFlowId));
    }

    private ApprovalFlowNode findNode(List<ApprovalFlowNode> nodes, Integer stepNo) {
        if (nodes == null || stepNo == null) {
            return null;
        }
        return nodes.stream().filter(n -> Objects.equals(n.getStepNo(), stepNo)).findFirst().orElse(null);
    }

    private ApprovalInstance requireInstance(Long instanceId) {
        if (instanceId == null) {
            throw new ServiceException("审批实例ID不能为空");
        }
        ApprovalInstance instance = instanceMapper.selectById(instanceId);
        if (instance == null) {
            throw new ServiceException("审批实例不存在");
        }
        return instance;
    }

    private ApprovalInstance findPendingByBiz(String bizType, Long bizId) {
        if (!StringUtils.hasText(bizType) || bizId == null) {
            return null;
        }
        return instanceMapper.selectOne(new LambdaQueryWrapper<ApprovalInstance>()
                .eq(ApprovalInstance::getBizType, normalizeBizType(bizType))
                .eq(ApprovalInstance::getBizId, bizId)
                .eq(ApprovalInstance::getStatus, STATUS_PENDING)
                .orderByDesc(ApprovalInstance::getInstanceId)
                .last("LIMIT 1"));
    }

    private void cancelPendingSilently(String bizType, Long bizId, LocalDateTime now) {
        List<ApprovalInstance> pendings = instanceMapper.selectList(new LambdaQueryWrapper<ApprovalInstance>()
                .eq(ApprovalInstance::getBizType, bizType)
                .eq(ApprovalInstance::getBizId, bizId)
                .eq(ApprovalInstance::getStatus, STATUS_PENDING));
        for (ApprovalInstance p : pendings) {
            p.setStatus(STATUS_CANCELLED);
            p.setFinishedAt(now);
            p.setUpdateTime(now);
            instanceMapper.updateById(p);
        }
    }

    private void invokeCallback(String bizType, java.util.function.Consumer<ApprovalLifecycleCallback> action) {
        for (ApprovalLifecycleCallback cb : callbacksProvider) {
            if (cb != null && bizType.equalsIgnoreCase(cb.bizType())) {
                action.accept(cb);
                return;
            }
        }
        log.debug("未找到业务类型 {} 对应的 ApprovalLifecycleCallback，跳过业务状态回写", bizType);
    }

    private Map<String, Object> emptyPage(int page, int size, long todoCount, boolean readOnly) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("records", List.of());
        res.put("total", 0);
        res.put("page", page);
        res.put("size", size);
        res.put("todoCount", todoCount);
        res.put("readOnly", readOnly);
        return res;
    }

    /** 审批写操作仅允许在归属机构本级视图执行：含下级汇总或切换到下级单位均为只读。 */
    private boolean isReadOnlyView() {
        return bizScope.includeChildren() || !bizScope.isViewingHomeOrg();
    }

    private String normalizeBizType(String bizType) {
        if (!StringUtils.hasText(bizType)) {
            throw new ServiceException("业务类型不能为空");
        }
        return bizType.trim().toUpperCase(Locale.ROOT);
    }

    private String truncate(String text, int max) {
        if (text == null) {
            return null;
        }
        String s = text.strip();
        return s.length() <= max ? s : s.substring(0, max);
    }

    /** 流程保存请求体 */
    @Data
    public static class FlowSaveRequest {
        private String flowName;
        private Integer enabled;
        private Integer allowWithdraw;
        private String remark;
        private List<FlowNodeRequest> nodes;
    }

    /** 流程节点请求体 */
    @Data
    public static class FlowNodeRequest {
        private String nodeName;
        private String approverType;
        private String approverValue;
        private Integer passOpinionRequired;
        private Integer rejectOpinionRequired;
    }
}

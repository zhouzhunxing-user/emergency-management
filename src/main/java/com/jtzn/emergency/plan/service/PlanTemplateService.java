package com.jtzn.emergency.plan.service;

import cn.hutool.core.text.csv.CsvUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanDisposal;
import com.jtzn.emergency.plan.entity.PlanDoc;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.entity.PlanTemplate;
import com.jtzn.emergency.plan.entity.PlanTemplateApply;
import com.jtzn.emergency.plan.entity.PlanTemplateFeedback;
import com.jtzn.emergency.plan.entity.PlanTemplateLog;
import com.jtzn.emergency.plan.mapper.PlanDisposalMapper;
import com.jtzn.emergency.plan.mapper.PlanDocMapper;
import com.jtzn.emergency.plan.mapper.PlanEventMapper;
import com.jtzn.emergency.plan.mapper.PlanTemplateApplyMapper;
import com.jtzn.emergency.plan.mapper.PlanTemplateFeedbackMapper;
import com.jtzn.emergency.plan.mapper.PlanTemplateLogMapper;
import com.jtzn.emergency.plan.mapper.PlanTemplateMapper;
import com.jtzn.emergency.plan.pojo.PlanNode;
import com.jtzn.emergency.plan.pojo.PlanResourceRef;
import com.jtzn.emergency.plan.pojo.PlanStaffRule;
import com.jtzn.emergency.plan.pojo.PlanTask;
import com.jtzn.emergency.resource.entity.RescueStaff;
import com.jtzn.emergency.resource.entity.RescueTask;
import com.jtzn.emergency.resource.entity.RescueTeam;
import com.jtzn.emergency.resource.entity.ResourceMaterial;
import com.jtzn.emergency.resource.entity.ResourceWarehouse;
import com.jtzn.emergency.resource.mapper.RescueStaffMapper;
import com.jtzn.emergency.resource.mapper.RescueTeamMapper;
import com.jtzn.emergency.resource.mapper.ResourceMaterialMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.StringWriter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 应急预案模板：结构维护、发布停用、修改留痕与使用反馈。
 */
@Service
@RequiredArgsConstructor
public class PlanTemplateService {

    /** 业务时区：统一按北京时间判断授权有效期 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final PlanTemplateMapper templateMapper;
    private final PlanTemplateLogMapper logMapper;
    private final PlanTemplateFeedbackMapper feedbackMapper;
    private final PlanTemplateApplyMapper applyMapper;
    private final PlanDocMapper planDocMapper;
    private final PlanEventMapper planEventMapper;
    private final PlanDisposalMapper planDisposalMapper;
    private final ResourceMaterialMapper materialMapper;
    private final RescueStaffMapper staffMapper;
    private final RescueTeamMapper teamMapper;
    private final com.jtzn.emergency.resource.mapper.RescueTaskMapper taskMapper;
    private final PlanSupport support;
    private final com.jtzn.emergency.system.mapper.SysOrgMapper orgMapper;
    private final com.jtzn.emergency.resource.mapper.ResourceWarehouseMapper warehouseMapper;
    private final com.jtzn.emergency.system.mapper.SysDeptMapper deptMapper;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private PlanTemplateGovernanceService governanceService;

    void setGovernanceService(PlanTemplateGovernanceService governanceService) {
        this.governanceService = governanceService;
    }

    /**
     * 模板库列表：严格按机构数据隔离，仅返回当前可读机构（本级可写、含下级只读）的模板，
     * 并一次性批量填充模板使用授权状态（applyStatus / canUse 等）。
     */
    public List<PlanTemplate> list(String keyword, String eventType, String status) {
        return list(keyword, eventType, null, status);
    }

    /**
     * 模板库列表：严格按机构数据隔离，仅返回当前可读机构（本级可写、含下级只读）的模板，
     * 并一次性批量填充模板使用授权状态（applyStatus / canUse 等）。
     */
    public List<PlanTemplate> list(String keyword, String eventType, String category, String status) {
        String key = keyword == null ? "" : keyword.strip();
        java.util.Set<Long> readable = support.readableOrgIds();
        List<PlanTemplate> rows = templateMapper.selectList(new LambdaQueryWrapper<PlanTemplate>()
                .in(PlanTemplate::getOrgId, readable)
                .eq(StringUtils.hasText(status), PlanTemplate::getStatus, status)
                .eq(StringUtils.hasText(eventType), PlanTemplate::getEventType, eventType)
                .eq(StringUtils.hasText(category), PlanTemplate::getCategory, category)
                .orderByDesc(PlanTemplate::getUpdateTime));
        // 多机构视图下一次性批量查询机构名称，避免逐条查询造成 N+1
        Map<Long, String> orgNames = support.orgNames(rows.stream()
                .map(PlanTemplate::getOrgId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(java.util.LinkedHashSet::new)));
        rows.forEach(item -> {
            item.setOrgName(orgNames.get(item.getOrgId()));
            item.setShared(false);
        });
        fillApplyStatus(rows);
        return rows.stream()
                .filter(item -> key.isEmpty() || contains(item.getTemplateName(), key)
                        || contains(item.getTemplateCode(), key) || contains(item.getKeywords(), key))
                .toList();
    }

    /**
     * 单次批量查询模板使用申请，为模板列表填充授权状态（零 N+1）。
     *
     * @param templates 模板列表
     */
    private void fillApplyStatus(List<PlanTemplate> templates) {
        if (templates == null || templates.isEmpty()) {
            return;
        }
        List<Long> templateIds = templates.stream()
                .map(PlanTemplate::getTemplateId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        List<PlanTemplateApply> applies = templateIds.isEmpty() ? List.of()
                : applyMapper.selectList(new LambdaQueryWrapper<PlanTemplateApply>()
                .in(PlanTemplateApply::getTemplateId, templateIds));
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        Long currentOrgId = support.currentOrgId();
        Map<String, List<PlanTemplateApply>> grouped = applies.stream()
                .filter(apply -> apply.getTemplateId() != null && apply.getOrgId() != null)
                .collect(Collectors.groupingBy(apply -> apply.getTemplateId() + ":" + apply.getOrgId()));
        for (PlanTemplate template : templates) {
            template.setApplyStatus("NONE");
            template.setApplyValidUntil(null);
            template.setApplyId(null);
            // 本机构已发布模板默认可直接编制预案，使用申请作为合规留痕与有效期管理并行保留
            template.setCanUse("PUBLISHED".equals(template.getStatus())
                    && Objects.equals(currentOrgId, template.getOrgId()));
            if (template.getTemplateId() == null || template.getOrgId() == null) {
                continue;
            }
            List<PlanTemplateApply> rows = grouped.get(template.getTemplateId() + ":" + template.getOrgId());
            if (rows == null || rows.isEmpty()) {
                continue;
            }
            // 1. 存在已通过且仍在有效期内的申请：取有效期最晚的一条
            PlanTemplateApply active = rows.stream()
                    .filter(apply -> "APPROVED".equals(apply.getStatus())
                            && apply.getValidUntil() != null
                            && !apply.getValidUntil().isBefore(today))
                    .max(Comparator.comparing(PlanTemplateApply::getValidUntil)
                            .thenComparing(PlanTemplateApply::getApplyId,
                                    Comparator.nullsFirst(Comparator.naturalOrder())))
                    .orElse(null);
            if (active != null) {
                template.setApplyStatus("APPROVED");
                template.setApplyValidUntil(active.getValidUntil());
                template.setApplyId(active.getApplyId());
                template.setCanUse("PUBLISHED".equals(template.getStatus())
                        && Objects.equals(currentOrgId, template.getOrgId()));
                continue;
            }
            // 2. 存在待审批申请：取最新一条
            PlanTemplateApply pending = latestByStatus(rows, "PENDING");
            if (pending != null) {
                template.setApplyStatus("PENDING");
                template.setApplyId(pending.getApplyId());
                continue;
            }
            // 3. 已通过但已过期：取最新一条
            PlanTemplateApply expired = rows.stream()
                    .filter(apply -> "APPROVED".equals(apply.getStatus())
                            && apply.getValidUntil() != null
                            && apply.getValidUntil().isBefore(today))
                    .max(latestApplyComparator())
                    .orElse(null);
            if (expired != null) {
                template.setApplyStatus("EXPIRED");
                template.setApplyValidUntil(expired.getValidUntil());
                template.setApplyId(expired.getApplyId());
                continue;
            }
            // 4. 已退回：取最新一条
            PlanTemplateApply rejected = latestByStatus(rows, "REJECTED");
            if (rejected != null) {
                template.setApplyStatus("REJECTED");
                template.setApplyId(rejected.getApplyId());
            }
        }
    }

    private PlanTemplateApply latestByStatus(List<PlanTemplateApply> rows, String status) {
        return rows.stream()
                .filter(apply -> status.equals(apply.getStatus()))
                .max(latestApplyComparator())
                .orElse(null);
    }

    private Comparator<PlanTemplateApply> latestApplyComparator() {
        return Comparator.comparing(PlanTemplateApply::getApplyId,
                Comparator.nullsFirst(Comparator.naturalOrder()));
    }

    /**
     * 模板人员规则与物资引用可选的关联对象，来自本机构资源台账。
     *
     * @return 物资、人员、队伍选项
     */
    public Map<String, Object> linkOptions() {
        Long orgId = support.currentOrgId();
        // 仓库名一次批量装载，物资下拉直接带「仓库名 + 实时库存」，避免同名多仓分不清且零 N+1
        Map<Long, String> warehouseNames = warehouseMapper.selectList(new LambdaQueryWrapper<ResourceWarehouse>()
                        .eq(ResourceWarehouse::getOrgId, orgId)).stream()
                .collect(java.util.stream.Collectors.toMap(
                        ResourceWarehouse::getWarehouseId, ResourceWarehouse::getWarehouseName, (a, b) -> a));
        List<Map<String, Object>> materials = materialMapper.selectList(new LambdaQueryWrapper<ResourceMaterial>()
                        .eq(ResourceMaterial::getOrgId, orgId)
                        .eq(ResourceMaterial::getStatus, 1)).stream()
                .map(item -> {
                    Map<String, Object> row = new java.util.LinkedHashMap<>();
                    row.put("materialId", item.getMaterialId());
                    row.put("materialName", item.getMaterialName());
                    row.put("unit", item.getUnit());
                    row.put("warehouseId", item.getWarehouseId());
                    row.put("warehouseName", item.getWarehouseId() == null ? null
                            : warehouseNames.get(item.getWarehouseId()));
                    row.put("quantity", item.getQuantity());
                    return row;
                }).toList();
        List<RescueTeam> teams = teamMapper.selectList(new LambdaQueryWrapper<RescueTeam>()
                .eq(RescueTeam::getOrgId, orgId));
        Map<Long, String> teamNames = teams.stream()
                .collect(java.util.stream.Collectors.toMap(RescueTeam::getTeamId, RescueTeam::getTeamName, (a, b) -> a));
        // P-11：选人下拉带可用状态，避免保存通过、点推送才报冲突
        Set<Long> busyStaff = taskMapper.selectList(new LambdaQueryWrapper<RescueTask>()
                        .eq(RescueTask::getOrgId, orgId)
                        .in(RescueTask::getTaskStatus, List.of("PENDING", "ACCEPTED"))).stream()
                .map(RescueTask::getStaffId).filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());
        LocalDate baseDate = LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"));
        List<Map<String, Object>> staff = staffMapper.selectList(new LambdaQueryWrapper<RescueStaff>()
                        .eq(RescueStaff::getOrgId, orgId)
                        .eq(RescueStaff::getAuditStatus, "APPROVED")).stream()
                .map(item -> {
                    Map<String, Object> row = new java.util.LinkedHashMap<>();
                    row.put("staffId", item.getStaffId());
                    row.put("staffName", item.getStaffName());
                    row.put("post", item.getPost());
                    row.put("teamId", item.getTeamId());
                    row.put("teamName", teamNames.getOrDefault(item.getTeamId(), "—"));
                    String reason = unavailableReason(item, busyStaff, baseDate);
                    row.put("available", reason == null);
                    row.put("unavailableReason", reason);
                    return row;
                }).toList();
        List<Map<String, Object>> teamRows = teams.stream().map(item -> {
            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("teamId", item.getTeamId());
            row.put("teamName", item.getTeamName());
            return row;
        }).toList();
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("materials", materials);
        result.put("staff", staff);
        result.put("teams", teamRows);
        // 任务「责任单位」下拉同时需要机构内设部门与应急队伍
        result.put("departments", deptMapper.selectOptionsByOrgId(orgId).stream().map(item -> {
            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("deptId", item.getDeptId());
            row.put("deptName", item.getDeptName());
            return row;
        }).toList());
        return result;
    }

    /**
     * 人员不可用原因：休假/培训/离岗期或已有在途任务；可用时返回 null。
     *
     * @param staff     救援人员
     * @param busyStaff 有在途任务的人员集合
     * @param today     业务日期
     * @return 不可用原因
     */
    private String unavailableReason(RescueStaff staff, Set<Long> busyStaff, LocalDate today) {
        if ("LEAVE".equals(staff.getStaffStatus())) {
            return "休假中";
        }
        if ("TRAINING".equals(staff.getStaffStatus())) {
            return "培训中";
        }
        if (staff.getLeaveEndDate() != null && !staff.getLeaveEndDate().isBefore(today)) {
            return "休假中";
        }
        if (busyStaff.contains(staff.getStaffId())
                || Integer.valueOf(1).equals(staff.getTaskBusy())) {
            return "已有在途任务";
        }
        return null;
    }

    public PlanTemplate detail(Long id) {
        PlanTemplate template = require(id);
        if (!support.readableOrgIds().contains(template.getOrgId())) {
            throw new ServiceException("模板不存在或无权查看");
        }
        template.setNodes(support.parseList(template.getNodesJson(), PlanNode.class));
        template.setTasks(support.parseList(template.getTasksJson(), PlanTask.class));
        template.setResources(support.parseList(template.getResourcesJson(), PlanResourceRef.class));
        template.setStaff(support.parseList(template.getStaffJson(), PlanStaffRule.class));
        template.setVariables(support.parseList(template.getVariablesJson(),
                com.jtzn.emergency.plan.pojo.PlanVariable.class));
        template.setOrgName(support.orgName(template.getOrgId()));
        template.setShared(false);
        fillApplyStatus(List.of(template));
        return template;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(PlanTemplate request) {
        return save(request, false);
    }

    /**
     * 保存预案模板：
     * - 草稿修改不刷版本号；
     * - 允许直接修改已停用模板（修改后转草稿待发布）；
     * - 修改已发布模板时版本号自动递增，支持 publishNow=true 一步保存并保持发布生效。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long save(PlanTemplate request, boolean publishNow) {
        support.assertLocalWrite();
        validate(request);
        fillJson(request);
        if (request.getTemplateId() == null) {
            if (publishNow) {
                if (!support.hasPermission("plan:template:publish")) {
                    throw new ServiceException("当前账号没有发布模板权限");
                }
                assertTemplatePublishable(request);
            }
            request.setOrgId(support.currentOrgId());
            // 统一号段发号：原子递增，无需再锁机构行
            request.setTemplateCode(StringUtils.hasText(request.getTemplateCode()) ? request.getTemplateCode()
                    : support.nextNo("MB"));
            request.setVersion(StringUtils.hasText(request.getVersion()) ? request.getVersion() : "V1.0");
            request.setStatus(publishNow ? "PUBLISHED" : "DRAFT");
            if (publishNow && request.getEffectiveDate() == null) {
                request.setEffectiveDate(LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")));
            }
            request.setShareScope("LOCAL");
            request.setUsageCount(0);
            request.setOwnerName(support.userName());
            request.setDataSource(StringUtils.hasText(request.getDataSource()) ? request.getDataSource() : "MANUAL");
            templateMapper.insert(request);
            if (publishNow) {
                writeLog(request, "CREATE", "新增模板并直接发布");
                writeLog(request, "PUBLISH", "新增模板直接发布生效");
                if (governanceService != null) {
                    governanceService.createBackup(request, "AUTO_PUBLISH");
                }
                notifyTemplatePublished(request);
            } else {
                writeLog(request, "CREATE", "新增模板");
            }
            return request.getTemplateId();
        }
        PlanTemplate entity = require(request.getTemplateId());
        if (!Objects.equals(support.currentOrgId(), entity.getOrgId())) {
            throw new ServiceException("只能修改本机构的模板");
        }
        if (publishNow) {
            if (!support.hasPermission("plan:template:publish")) {
                throw new ServiceException("当前账号没有发布模板权限");
            }
            assertTemplatePublishable(request);
        }
        request.setOrgId(entity.getOrgId());
        request.setTemplateCode(entity.getTemplateCode());
        boolean wasPublished = "PUBLISHED".equals(entity.getStatus());
        boolean wasDisabled = "DISABLED".equals(entity.getStatus());
        String nextStatus = publishNow ? "PUBLISHED" : (wasPublished || wasDisabled ? "DRAFT" : entity.getStatus());
        request.setStatus(nextStatus);
        // 彻底取消跨机构共享模板：无论前端传入什么值，模板共享范围恒为本级 LOCAL
        request.setShareScope("LOCAL");
        request.setSourceEventId(entity.getSourceEventId());
        request.setOwnerName(entity.getOwnerName());
        request.setUsageCount(entity.getUsageCount());
        request.setDataSource(entity.getDataSource());
        request.setVersion(wasPublished ? nextVersion(entity.getVersion()) : entity.getVersion());
        if (publishNow) {
            request.setEffectiveDate(entity.getEffectiveDate() == null ? LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")) : entity.getEffectiveDate());
        } else if (request.getEffectiveDate() == null) {
            request.setEffectiveDate(entity.getEffectiveDate());
        }
        templateMapper.update(null, new LambdaUpdateWrapper<PlanTemplate>()
                .eq(PlanTemplate::getTemplateId, entity.getTemplateId())
                .set(PlanTemplate::getTemplateName, request.getTemplateName())
                .set(PlanTemplate::getCategory, request.getCategory())
                .set(PlanTemplate::getEventType, request.getEventType())
                .set(PlanTemplate::getLevels, request.getLevels())
                .set(PlanTemplate::getImpacts, request.getImpacts())
                .set(PlanTemplate::getImpactScope, request.getImpactScope())
                .set(PlanTemplate::getRoads, request.getRoads())
                .set(PlanTemplate::getDirection, request.getDirection())
                .set(PlanTemplate::getRegion, request.getRegion())
                .set(PlanTemplate::getEnvFactors, request.getEnvFactors())
                .set(PlanTemplate::getKeywords, request.getKeywords())
                .set(PlanTemplate::getDescription, request.getDescription())
                .set(PlanTemplate::getShareScope, request.getShareScope())
                .set(PlanTemplate::getStatus, request.getStatus())
                .set(PlanTemplate::getVersion, request.getVersion())
                .set(PlanTemplate::getEffectiveDate, request.getEffectiveDate())
                .set(PlanTemplate::getNodesJson, request.getNodesJson())
                .set(PlanTemplate::getTasksJson, request.getTasksJson())
                .set(PlanTemplate::getResourcesJson, request.getResourcesJson())
                .set(PlanTemplate::getStaffJson, request.getStaffJson())
                .set(PlanTemplate::getVariablesJson, request.getVariablesJson()));
        if (publishNow) {
            if (wasPublished) {
                writeLog(request, "UPDATE", "修订已发布模板并保持生效，版本升至 " + request.getVersion());
            } else {
                writeLog(request, "UPDATE", "修改模板并直接发布，当前版本 " + request.getVersion());
            }
            writeLog(request, "PUBLISH", "修订版本 " + request.getVersion() + " 直接发布生效");
            if (governanceService != null) {
                governanceService.createBackup(request, "AUTO_PUBLISH");
            }
            notifyTemplatePublished(request);
        } else if (wasPublished) {
            writeLog(request, "UPDATE", "模板修改，版本升至 " + request.getVersion() + "，需重新发布后生效");
        } else if (wasDisabled) {
            writeLog(request, "UPDATE", "修订已停用模板，转为草稿待重新发布");
        } else {
            writeLog(request, "UPDATE", "修改草稿模板内容");
        }
        return entity.getTemplateId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void publish(Long id, LocalDate effectiveDate) {
        support.assertLocalWrite();
        PlanTemplate template = requireLocal(id);
        if (!"DRAFT".equals(template.getStatus()) && !"DISABLED".equals(template.getStatus())) {
            throw new ServiceException("仅草稿或已停用模板可发布");
        }
        assertTemplatePublishable(template);
        template.setStatus("PUBLISHED");
        template.setEffectiveDate(effectiveDate == null ? LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")) : effectiveDate);
        int updated = templateMapper.update(null, new LambdaUpdateWrapper<PlanTemplate>()
                .eq(PlanTemplate::getTemplateId, id)
                .in(PlanTemplate::getStatus, List.of("DRAFT", "DISABLED"))
                .set(PlanTemplate::getStatus, "PUBLISHED")
                .set(PlanTemplate::getEffectiveDate, template.getEffectiveDate()));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        writeLog(template, "PUBLISH", "发布模板");
        if (governanceService != null) {
            governanceService.createBackup(template, "AUTO_PUBLISH");
        }
        notifyTemplatePublished(template);
    }

    private void assertTemplatePublishable(PlanTemplate template) {
        if (governanceService != null) {
            governanceService.assertPublishable(template, support.currentOrgId());
            return;
        }
        if (template.getNodesJson() == null || support.parseList(template.getNodesJson(), PlanNode.class).isEmpty()) {
            throw new ServiceException("模板缺少处置流程节点，不能发布");
        }
    }

    private void notifyTemplatePublished(PlanTemplate template) {
        // P-10：按收件人权限分流跳转路径，避免仅有编制权的用户被带到无权限的模板页
        List<Long> receivers = support.receiversByPermission(template.getOrgId(), "plan:doc:create");
        List<Long> templateViewers = support.receiversByPermission(template.getOrgId(), "plan:template:list");
        Map<String, String> vars = support.vars("orgName", support.orgName(template.getOrgId()),
                "templateName", template.getTemplateName(),
                "templateCode", template.getTemplateCode(),
                "version", template.getVersion(),
                "effectiveDate", template.getEffectiveDate() == null ? LocalDate.now(BUSINESS_ZONE).toString()
                        : template.getEffectiveDate().toString());
        String dedup = "PLAN_TEMPLATE_PUBLISHED:%d:%s:%d".formatted(template.getTemplateId(),
                template.getVersion(), System.currentTimeMillis());
        for (Long userId : receivers) {
            String path = templateViewers.contains(userId)
                    ? "/plan/templates"
                    : "/plan/editor?templateId=" + template.getTemplateId();
            support.notifyToUser(template.getOrgId(), userId, "PLAN_TEMPLATE_PUBLISHED", "PLAN_TEMPLATE",
                    template.getTemplateId(), path, dedup + ":" + userId, vars);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void disable(Long id) {
        support.assertLocalWrite();
        PlanTemplate template = requireLocal(id);
        if (!"PUBLISHED".equals(template.getStatus())) {
            throw new ServiceException("仅已发布模板可停用");
        }
        template.setStatus("DISABLED");
        int updated = templateMapper.update(null, new LambdaUpdateWrapper<PlanTemplate>()
                .eq(PlanTemplate::getTemplateId, id)
                .eq(PlanTemplate::getStatus, "PUBLISHED")
                .set(PlanTemplate::getStatus, "DISABLED"));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        writeLog(template, "DISABLE", "停用模板");
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        support.assertLocalWrite();
        PlanTemplate template = requireLocal(id);
        if ("PUBLISHED".equals(template.getStatus())) {
            throw new ServiceException("已发布模板不能删除，请先停用");
        }
        long used = planDocMapper.selectCount(new LambdaQueryWrapper<PlanDoc>()
                .eq(PlanDoc::getTemplateId, id))
                + planEventMapper.selectCount(new LambdaQueryWrapper<PlanEvent>()
                .eq(PlanEvent::getLinkedTemplateId, id))
                + planDisposalMapper.selectCount(new LambdaQueryWrapper<PlanDisposal>()
                .eq(PlanDisposal::getTemplateId, id));
        if (used > 0) {
            throw new ServiceException("该模板已被预案、事件或处置方案引用，不能删除");
        }
        logMapper.delete(new LambdaQueryWrapper<PlanTemplateLog>()
                .eq(PlanTemplateLog::getTemplateId, id));
        feedbackMapper.delete(new LambdaQueryWrapper<PlanTemplateFeedback>()
                .eq(PlanTemplateFeedback::getTemplateId, id));
        templateMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public void addFeedback(Long id, PlanTemplateFeedback request) {
        support.assertLocalWrite();
        PlanTemplate template = requireLocal(id);
        if (request.getScore() != null
                && (request.getScore().compareTo(BigDecimal.ONE) < 0
                || request.getScore().compareTo(BigDecimal.valueOf(5)) > 0)) {
            throw new ServiceException("评分需在 1—5 之间");
        }
        request.setFeedbackId(null);
        request.setOrgId(template.getOrgId());
        request.setTemplateId(id);
        request.setUserName(support.userName());
        request.setFeedbackDate(request.getFeedbackDate() == null ? LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")) : request.getFeedbackDate());
        feedbackMapper.insert(request);
        writeLog(template, "FEEDBACK", "提交模板使用反馈");
    }

    public List<PlanTemplateLog> logs(Long id) {
        requireReadable(id);
        return logMapper.selectList(new LambdaQueryWrapper<PlanTemplateLog>()
                .eq(PlanTemplateLog::getTemplateId, id)
                .orderByDesc(PlanTemplateLog::getLogId));
    }

    public List<PlanTemplateFeedback> feedbacks(Long id) {
        requireReadable(id);
        return feedbackMapper.selectList(new LambdaQueryWrapper<PlanTemplateFeedback>()
                .eq(PlanTemplateFeedback::getTemplateId, id)
                .orderByDesc(PlanTemplateFeedback::getFeedbackId));
    }

    public long publishedCount() {
        return templateMapper.selectCount(new LambdaQueryWrapper<PlanTemplate>()
                .in(PlanTemplate::getOrgId, support.readableOrgIds())
                .eq(PlanTemplate::getStatus, "PUBLISHED"));
    }

    public String exportLogsCsv(Long id) {
        PlanTemplate template = detail(id);
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine("模板编号", safe(template.getTemplateCode()), "模板名称", safe(template.getTemplateName()));
            csv.writeLine("序号", "时间", "动作", "版本", "操作人", "说明");
            List<PlanTemplateLog> logs = logs(id);
            for (int i = 0; i < logs.size(); i++) {
                PlanTemplateLog log = logs.get(i);
                csv.writeLine(String.valueOf(i + 1),
                        log.getCreateTime() == null ? "" : log.getCreateTime().toString(),
                        actionText(log.getAction()), safe(log.getVersion()), safe(log.getOperator()),
                        safe(log.getNote()));
            }
        }
        return "\uFEFF" + output.toString();
    }

    /**
     * 事件匹配可用的已发布模板：严格机构隔离，仅返回本机构已发布模板。
     */
    public List<PlanTemplate> publishedForMatch(Long orgId, String eventType) {
        if (orgId == null) {
            return List.of();
        }
        List<PlanTemplate> rows = templateMapper.selectList(new LambdaQueryWrapper<PlanTemplate>()
                .eq(PlanTemplate::getOrgId, orgId)
                .eq(PlanTemplate::getStatus, "PUBLISHED")
                .eq(StringUtils.hasText(eventType), PlanTemplate::getEventType, eventType)
                .orderByDesc(PlanTemplate::getUsageCount));
        Map<Long, String> orgNames = support.orgNames(rows.stream()
                .map(PlanTemplate::getOrgId).filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new)));
        return rows.stream()
                .peek(item -> {
                    item.setOrgName(orgNames.get(item.getOrgId()));
                    item.setShared(false);
                })
                .sorted((a, b) -> {
                    int ua = a.getUsageCount() == null ? 0 : a.getUsageCount();
                    int ub = b.getUsageCount() == null ? 0 : b.getUsageCount();
                    return Integer.compare(ub, ua);
                })
                .toList();
    }

    public void incrementUsage(Long id) {
        if (id == null) {
            return;
        }
        // 原子自增，不覆盖上级模板的 update_by / update_time
        templateMapper.update(null, new LambdaUpdateWrapper<PlanTemplate>()
                .eq(PlanTemplate::getTemplateId, id)
                .setSql("usage_count = COALESCE(usage_count, 0) + 1"));
    }

    private void validate(PlanTemplate request) {
        if (!StringUtils.hasText(request.getTemplateName())) {
            throw new ServiceException("模板名称不能为空");
        }
        if (!StringUtils.hasText(request.getCategory())) {
            throw new ServiceException("请选择预案类型");
        }
        if (!StringUtils.hasText(request.getEventType())) {
            throw new ServiceException("请选择事件类别");
        }
        if (request.getNodes() == null || request.getNodes().isEmpty()) {
            throw new ServiceException("至少需要一个处置流程节点");
        }
        int index = 1;
        for (PlanNode node : request.getNodes()) {
            if (!StringUtils.hasText(node.getName())) {
                throw new ServiceException("处置流程节点名称不能为空");
            }
            node.setNo(index++);
        }
        if (request.getResources() != null) {
            for (PlanResourceRef ref : request.getResources()) {
                if (!StringUtils.hasText(ref.getName())) {
                    continue;
                }
                if (ref.getQty() == null || ref.getQty().compareTo(java.math.BigDecimal.ZERO) <= 0) {
                    throw new ServiceException("联动物资数量需大于 0");
                }
            }
        }
    }

    private void fillJson(PlanTemplate request) {
        request.setNodesJson(support.toJson(request.getNodes()));
        request.setTasksJson(support.toJson(request.getTasks()));
        request.setResourcesJson(support.toJson(request.getResources()));
        request.setStaffJson(support.toJson(request.getStaff()));
        request.setVariablesJson(support.toJson(request.getVariables()));
    }

    private PlanTemplate require(Long id) {
        PlanTemplate template = templateMapper.selectById(id);
        if (template == null) {
            throw new ServiceException("模板不存在");
        }
        return template;
    }


    private PlanTemplate requireReadable(Long id) {
        PlanTemplate template = require(id);
        if (!support.readableOrgIds().contains(template.getOrgId())) {
            throw new ServiceException("模板不存在或无权查看");
        }
        return template;
    }

    private PlanTemplate requireLocal(Long id) {
        PlanTemplate template = require(id);
        if (!Objects.equals(support.currentOrgId(), template.getOrgId())) {
            throw new ServiceException("只能维护本机构的模板");
        }
        return template;
    }

    private void writeLog(PlanTemplate template, String action, String note) {
        PlanTemplateLog log = new PlanTemplateLog();
        log.setOrgId(template.getOrgId());
        log.setTemplateId(template.getTemplateId());
        log.setAction(action);
        log.setVersion(template.getVersion());
        log.setOperator(support.userName());
        log.setNote(note);
        logMapper.insert(log);
    }

    private String nextVersion(String version) {
        if (!StringUtils.hasText(version) || !version.startsWith("V")) {
            return "V1.1";
        }
        String[] parts = version.substring(1).split("\\.");
        try {
            int major = Integer.parseInt(parts[0]);
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            return "V%d.%d".formatted(major, minor + 1);
        } catch (NumberFormatException ex) {
            return "V1.1";
        }
    }

    private String actionText(String action) {
        return switch (action == null ? "" : action) {
            case "CREATE" -> "新增";
            case "UPDATE" -> "修改";
            case "PUBLISH" -> "发布";
            case "DISABLE" -> "停用";
            case "FEEDBACK" -> "反馈";
            case "BACKUP" -> "备份";
            case "RESTORE" -> "恢复";
            case "APPLY_VALIDITY" -> "调整有效期";
            default -> action;
        };
    }

    private boolean contains(String source, String key) {
        return source != null && source.contains(key);
    }

    /** 统一走 CsvExportUtils，防公式注入口径全平台一致。 */
    private String safe(Object value) {
        return com.jtzn.emergency.common.export.CsvExportUtils.safe(value);
    }
}

package com.jtzn.emergency.plan.service;

import cn.hutool.core.text.csv.CsvUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.jtzn.emergency.common.export.CsvExportUtils;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanDoc;
import com.jtzn.emergency.plan.entity.PlanDrill;
import com.jtzn.emergency.plan.mapper.PlanDocMapper;
import com.jtzn.emergency.plan.mapper.PlanDrillMapper;
import com.jtzn.emergency.resource.entity.RescueStaff;
import com.jtzn.emergency.resource.entity.RescueTeam;
import com.jtzn.emergency.resource.mapper.RescueStaffMapper;
import com.jtzn.emergency.resource.mapper.RescueTeamMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.StringWriter;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 预案演练与培训：计划、模拟推演、完成登记、整改闭环与预案修订联动。
 */
@Service
@RequiredArgsConstructor
public class PlanDrillService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final Set<String> VALID_MODES = Set.of("FIELD", "DESKTOP", "TRAINING");
    private static final Set<String> VALID_SIM_STATUS = Set.of("PASS", "ISSUE", "SKIP");

    private final PlanDrillMapper drillMapper;
    private final PlanDocMapper planDocMapper;
    private final PlanSupport support;
    private final RescueStaffMapper staffMapper;
    private final RescueTeamMapper teamMapper;
    private final PlanDocService planDocService;

    /**
     * 当前机构已审核通过的应急人员轻量下拉，供新增/编辑演练独立选择，不复用分页台账。
     */
    public List<Map<String, Object>> staffOptions() {
        Long orgId = support.currentOrgId();
        List<RescueStaff> staffList = staffMapper.selectList(new LambdaQueryWrapper<RescueStaff>()
                .eq(RescueStaff::getOrgId, orgId)
                .eq(RescueStaff::getAuditStatus, "APPROVED")
                .orderByAsc(RescueStaff::getStaffName)
                .orderByAsc(RescueStaff::getStaffId));
        if (staffList.isEmpty()) {
            return List.of();
        }
        Map<Long, String> teamNames = teamMapper.selectList(new LambdaQueryWrapper<RescueTeam>()
                        .eq(RescueTeam::getOrgId, orgId)).stream()
                .collect(Collectors.toMap(RescueTeam::getTeamId,
                        t -> t.getTeamName() == null ? "" : t.getTeamName(), (a, b) -> a));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (RescueStaff staff : staffList) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("staffId", staff.getStaffId());
            item.put("staffName", staff.getStaffName());
            item.put("post", staff.getPost());
            item.put("teamName", staff.getTeamId() == null ? "" : teamNames.getOrDefault(staff.getTeamId(), ""));
            rows.add(item);
        }
        return rows;
    }

    public List<PlanDrill> list(String status, Long planId) {
        return list(status, planId, null, null, null, null, null);
    }

    public List<PlanDrill> list(String status, Long planId, String drillType, String rectifyStatus,
                                LocalDate startDate, LocalDate endDate, String keyword) {
        String cleanKeyword = StringUtils.hasText(keyword) ? keyword.strip() : null;
        LambdaQueryWrapper<PlanDrill> wrapper = new LambdaQueryWrapper<PlanDrill>()
                .in(PlanDrill::getOrgId, support.readableOrgIds())
                .eq(StringUtils.hasText(status), PlanDrill::getStatus, status)
                .eq(planId != null, PlanDrill::getPlanId, planId)
                .eq(StringUtils.hasText(drillType), PlanDrill::getDrillType, drillType)
                .eq(StringUtils.hasText(rectifyStatus), PlanDrill::getRectifyStatus, rectifyStatus)
                .ge(startDate != null, PlanDrill::getPlannedDate, startDate)
                .le(endDate != null, PlanDrill::getPlannedDate, endDate)
                .orderByAsc(PlanDrill::getPlannedDate)
                .orderByDesc(PlanDrill::getDrillId);
        if (cleanKeyword != null) {
            wrapper.and(w -> w.like(PlanDrill::getDrillName, cleanKeyword)
                    .or().like(PlanDrill::getOrganizer, cleanKeyword)
                    .or().like(PlanDrill::getParticipants, cleanKeyword));
        }
        List<PlanDrill> list = drillMapper.selectList(wrapper);
        Map<Long, PlanDoc> planMap = planDocMapper.selectList(new LambdaQueryWrapper<PlanDoc>()
                        .in(PlanDoc::getOrgId, support.readableOrgIds())).stream()
                .collect(Collectors.toMap(PlanDoc::getPlanId, doc -> doc, (a, b) -> a));
        Map<Long, String> orgNames = support.orgNames(list.stream()
                .map(PlanDrill::getOrgId).filter(Objects::nonNull)
                .collect(Collectors.toCollection(java.util.LinkedHashSet::new)));
        return list.stream().peek(item -> {
            PlanDoc linked = item.getPlanId() == null ? null : planMap.get(item.getPlanId());
            item.setPlanName(linked == null ? null : linked.getPlanName());
            PlanDoc revised = item.getRevisedPlanId() == null ? null : planMap.get(item.getRevisedPlanId());
            if (revised != null) {
                item.setRevisedPlanVersion(revised.getVersion());
                item.setRevisedPlanName(revised.getPlanName());
            } else {
                item.setRevisedPlanId(null);
                item.setRevisedPlanVersion(null);
                item.setRevisedPlanName(null);
            }
            if (!StringUtils.hasText(item.getDrillMode())) {
                item.setDrillMode("TRAINING".equals(item.getDrillType()) ? "TRAINING" : "FIELD");
            }
            if (!StringUtils.hasText(item.getRectifyStatus())) {
                item.setRectifyStatus("NONE");
            }
            item.setSimSteps(support.parseMapList(item.getSimStepsJson()));
            item.setOrgName(orgNames.get(item.getOrgId()));
        }).toList();
    }

    public String exportCsv(String status, Long planId, String drillType, String rectifyStatus,
                            LocalDate startDate, LocalDate endDate, String keyword) {
        List<PlanDrill> rows = list(status, planId, drillType, rectifyStatus, startDate, endDate, keyword);
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine("名称", "类型", "方式", "关联预案", "计划日期", "实际日期", "组织人", "参与人员",
                    "状态", "整改状态", "整改责任人", "整改期限", "结果摘要", "发现问题", "整改说明", "所属机构");
            for (PlanDrill item : rows) {
                csv.writeLine(
                        CsvExportUtils.safe(item.getDrillName()),
                        "TRAINING".equals(item.getDrillType()) ? "培训" : "演练",
                        drillModeLabel(item.getDrillMode()),
                        CsvExportUtils.safe(item.getPlanName()),
                        item.getPlannedDate() == null ? "" : item.getPlannedDate().toString(),
                        item.getActualDate() == null ? "" : item.getActualDate().toString(),
                        CsvExportUtils.safe(item.getOrganizer()),
                        CsvExportUtils.safe(item.getParticipants()),
                        statusLabel(item.getStatus()),
                        rectifyStatusLabel(item.getRectifyStatus()),
                        CsvExportUtils.safe(item.getRectifyOwner()),
                        item.getRectifyDueDate() == null ? "" : item.getRectifyDueDate().toString(),
                        CsvExportUtils.safe(item.getResult()),
                        CsvExportUtils.safe(item.getIssues()),
                        CsvExportUtils.safe(item.getRectifyNote()),
                        CsvExportUtils.safe(item.getOrgName())
                );
            }
        }
        return "\uFEFF" + output;
    }

    public long plannedCount() {
        return drillMapper.selectCount(new LambdaQueryWrapper<PlanDrill>()
                .in(PlanDrill::getOrgId, support.readableOrgIds())
                .eq(PlanDrill::getStatus, "PLANNED"));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(PlanDrill request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getDrillName())) {
            throw new ServiceException("演练名称不能为空");
        }
        if (request.getPlannedDate() == null) {
            throw new ServiceException("请填写计划日期");
        }
        PlanDrill entity = null;
        if (request.getDrillId() != null) {
            entity = drillMapper.selectById(request.getDrillId());
            if (entity == null || !Objects.equals(support.currentOrgId(), entity.getOrgId())) {
                throw new ServiceException("只能维护本机构的演练计划");
            }
            if (!"PLANNED".equals(entity.getStatus())) {
                throw new ServiceException("仅待开展的演练计划可以编辑");
            }
        }
        String drillType = StringUtils.hasText(request.getDrillType()) ? request.getDrillType().strip() : "DRILL";
        if (!"DRILL".equals(drillType) && !"TRAINING".equals(drillType)) {
            throw new ServiceException("不支持的演练/培训类型");
        }
        request.setDrillType(drillType);

        String drillMode = StringUtils.hasText(request.getDrillMode()) ? request.getDrillMode().strip() : null;
        if ("TRAINING".equals(drillType)) {
            if (drillMode == null) {
                drillMode = "TRAINING";
            } else if (!"TRAINING".equals(drillMode)) {
                throw new ServiceException("培训记录仅支持专题培训方式");
            }
        } else {
            if (drillMode == null) {
                drillMode = "FIELD";
            } else if ("TRAINING".equals(drillMode)) {
                throw new ServiceException("演练记录不支持专题培训方式，请选择现场演练或桌面模拟推演");
            }
        }
        if (!VALID_MODES.contains(drillMode)) {
            throw new ServiceException("演练方式不合法，仅支持 FIELD/DESKTOP/TRAINING");
        }
        request.setDrillMode(drillMode);

        if ("DESKTOP".equals(drillMode) && request.getPlanId() == null) {
            throw new ServiceException("桌面模拟推演必须关联已发布的应急预案");
        }
        boolean planChanged = entity == null || !Objects.equals(request.getPlanId(), entity.getPlanId());
        if (request.getPlanId() != null && (planChanged || "DESKTOP".equals(drillMode))) {
            PlanDoc plan = planDocMapper.selectById(request.getPlanId());
            if (plan == null || !Objects.equals(support.currentOrgId(), plan.getOrgId())) {
                throw new ServiceException("关联预案不存在或不属于本机构");
            }
            if (!"PUBLISHED".equals(plan.getStatus())) {
                throw new ServiceException("演练计划只能关联已发布的预案");
            }
        }

        resolveAndMergeParticipants(request);

        if (entity == null) {
            request.setOrgId(support.currentOrgId());
            request.setStatus("PLANNED");
            request.setRectifyStatus("NONE");
            request.setRectifyOwner(null);
            request.setRectifyDueDate(null);
            request.setRectifyNote(null);
            request.setSimStepsJson(null);
            request.setRevisedPlanId(null);
            drillMapper.insert(request);
            return request.getDrillId();
        }
        request.setOrgId(entity.getOrgId());
        request.setStatus(entity.getStatus());
        drillMapper.update(null, new LambdaUpdateWrapper<PlanDrill>()
                .eq(PlanDrill::getDrillId, entity.getDrillId())
                .set(PlanDrill::getPlanId, request.getPlanId())
                .set(PlanDrill::getDrillName, request.getDrillName())
                .set(PlanDrill::getDrillType, request.getDrillType())
                .set(PlanDrill::getDrillMode, request.getDrillMode())
                .set(PlanDrill::getPlannedDate, request.getPlannedDate())
                .set(PlanDrill::getOrganizer, request.getOrganizer())
                .set(PlanDrill::getParticipants, request.getParticipants())
                .set(PlanDrill::getParticipantIds, request.getParticipantIds()));
        return entity.getDrillId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void finish(Long id, LocalDate actualDate, String result, String issues) {
        finish(id, actualDate, result, issues, null, Boolean.FALSE, null, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void finish(Long id, LocalDate actualDate, String result, String issues,
                       List<Map<String, Object>> simSteps, Boolean needRectify,
                       String rectifyOwner, LocalDate rectifyDueDate) {
        support.assertLocalWrite();
        PlanDrill drill = requireLocal(id);
        if (!"PLANNED".equals(drill.getStatus())) {
            throw new ServiceException("该演练计划已处理");
        }
        boolean rectify = Boolean.TRUE.equals(needRectify);
        String finalRectifyStatus;
        String finalRectifyOwner;
        LocalDate finalRectifyDueDate;
        if (rectify) {
            if (!StringUtils.hasText(rectifyOwner)) {
                throw new ServiceException("形成整改项时请填写整改责任人");
            }
            finalRectifyStatus = "PENDING";
            finalRectifyOwner = rectifyOwner.strip();
            if (finalRectifyOwner.length() > 100) {
                throw new ServiceException("整改责任人不能超过 100 字");
            }
            finalRectifyDueDate = rectifyDueDate;
        } else {
            finalRectifyStatus = "NONE";
            finalRectifyOwner = null;
            finalRectifyDueDate = null;
        }

        List<Map<String, Object>> normalizedSteps = normalizeSimSteps(simSteps);
        String simStepsJson = normalizedSteps.isEmpty() ? null : support.toJson(normalizedSteps);

        String finalResult = StringUtils.hasText(result) ? result.strip() : null;
        if (finalResult == null && !normalizedSteps.isEmpty()) {
            long passCount = normalizedSteps.stream().filter(s -> "PASS".equals(s.get("status"))).count();
            long issueCount = normalizedSteps.stream().filter(s -> "ISSUE".equals(s.get("status"))).count();
            long skipCount = normalizedSteps.stream().filter(s -> "SKIP".equals(s.get("status"))).count();
            finalResult = "共推演 " + normalizedSteps.size() + " 个节点，达标 " + passCount
                    + " 个，发现问题 " + issueCount + " 个"
                    + (skipCount > 0 ? "，跳过 " + skipCount + " 个" : "");
        }

        LocalDate doneDate = actualDate == null ? LocalDate.now(BUSINESS_ZONE) : actualDate;
        int updated = drillMapper.update(null, new LambdaUpdateWrapper<PlanDrill>()
                .eq(PlanDrill::getDrillId, id)
                .eq(PlanDrill::getStatus, "PLANNED")
                .set(PlanDrill::getStatus, "DONE")
                .set(PlanDrill::getActualDate, doneDate)
                .set(PlanDrill::getResult, finalResult)
                .set(PlanDrill::getIssues, issues)
                .set(PlanDrill::getSimStepsJson, simStepsJson)
                .set(PlanDrill::getRectifyStatus, finalRectifyStatus)
                .set(PlanDrill::getRectifyOwner, finalRectifyOwner)
                .set(PlanDrill::getRectifyDueDate, finalRectifyDueDate)
                .set(PlanDrill::getRectifyNote, null));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void rectify(Long id, String rectifyNote) {
        support.assertLocalWrite();
        PlanDrill drill = requireLocal(id);
        if (!"DONE".equals(drill.getStatus())) {
            throw new ServiceException("仅已完成的演练/培训可进行整改闭环");
        }
        if (!"PENDING".equals(drill.getRectifyStatus())) {
            throw new ServiceException("当前记录不处于待整改状态");
        }
        String cleanNote = StringUtils.hasText(rectifyNote) ? rectifyNote.strip() : "已完成整改";
        if (cleanNote.length() > 500) {
            throw new ServiceException("整改完成说明不能超过 500 字");
        }
        int updated = drillMapper.update(null, new LambdaUpdateWrapper<PlanDrill>()
                .eq(PlanDrill::getDrillId, id)
                .eq(PlanDrill::getStatus, "DONE")
                .eq(PlanDrill::getRectifyStatus, "PENDING")
                .set(PlanDrill::getRectifyStatus, "DONE")
                .set(PlanDrill::getRectifyNote, cleanNote));
        if (updated == 0) {
            throw new ServiceException("整改状态已变更，请刷新后重试");
        }
    }

    /**
     * 从已完成且关联已发布预案的演练记录一键发起预案修订稿（幂等防重）。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long revisePlan(Long id) {
        support.assertLocalWrite();
        PlanDrill drill = requireLocal(id);
        if (!"DONE".equals(drill.getStatus())) {
            throw new ServiceException("仅已完成的演练/培训可发起预案修订");
        }
        if (drill.getPlanId() == null) {
            throw new ServiceException("该演练未关联预案，无法发起预案修订");
        }
        if (drill.getRevisedPlanId() != null) {
            PlanDoc existing = planDocMapper.selectById(drill.getRevisedPlanId());
            if (existing != null) {
                return existing.getPlanId();
            }
        }
        Long revisedPlanId = planDocService.createRevisionFromDrill(
                drill.getPlanId(), drill.getDrillName(), drill.getIssues());
        drillMapper.update(null, new LambdaUpdateWrapper<PlanDrill>()
                .eq(PlanDrill::getDrillId, id)
                .set(PlanDrill::getRevisedPlanId, revisedPlanId));
        return revisedPlanId;
    }

    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long id) {
        support.assertLocalWrite();
        PlanDrill drill = requireLocal(id);
        if (!"PLANNED".equals(drill.getStatus())) {
            throw new ServiceException("该演练计划已处理");
        }
        drill.setStatus("CANCELED");
        int updated = drillMapper.update(null, new LambdaUpdateWrapper<PlanDrill>()
                .eq(PlanDrill::getDrillId, id)
                .eq(PlanDrill::getStatus, "PLANNED")
                .set(PlanDrill::getStatus, "CANCELED"));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        support.assertLocalWrite();
        PlanDrill drill = requireLocal(id);
        if ("DONE".equals(drill.getStatus())) {
            throw new ServiceException("已完成的演练/培训记录需保留归档，不能删除");
        }
        drillMapper.deleteById(id);
    }

    /**
     * 计划日期在指定范围内的待办演练，供调度提醒。
     */
    public List<PlanDrill> upcoming(Long orgId, LocalDate from, LocalDate to) {
        return drillMapper.selectList(new LambdaQueryWrapper<PlanDrill>()
                .eq(PlanDrill::getOrgId, orgId)
                .eq(PlanDrill::getStatus, "PLANNED")
                .ge(PlanDrill::getPlannedDate, from)
                .le(PlanDrill::getPlannedDate, to));
    }

    private void resolveAndMergeParticipants(PlanDrill request) {
        if (!StringUtils.hasText(request.getParticipantIds())) {
            request.setParticipantIds(null);
            return;
        }
        Set<Long> idSet = new LinkedHashSet<>();
        for (String token : request.getParticipantIds().split(",")) {
            if (!StringUtils.hasText(token)) {
                continue;
            }
            try {
                idSet.add(Long.parseLong(token.strip()));
            } catch (NumberFormatException ex) {
                throw new ServiceException("参与人员ID格式不正确");
            }
        }
        if (idSet.isEmpty()) {
            request.setParticipantIds(null);
            return;
        }
        List<RescueStaff> matched = staffMapper.selectBatchIds(idSet);
        Long localOrgId = support.currentOrgId();
        Map<Long, RescueStaff> byId = matched.stream()
                .filter(s -> Objects.equals(localOrgId, s.getOrgId()))
                .collect(Collectors.toMap(RescueStaff::getStaffId, s -> s, (a, b) -> a));
        if (byId.size() != idSet.size()) {
            throw new ServiceException("关联的应急人员不存在或不属于本机构");
        }
        String mergedIds = idSet.stream().map(String::valueOf).collect(Collectors.joining(","));
        if (mergedIds.length() > 500) {
            throw new ServiceException("关联参与人员过多，请精简后重试");
        }
        request.setParticipantIds(mergedIds);
        Set<String> names = new LinkedHashSet<>();
        for (Long sid : idSet) {
            RescueStaff staff = byId.get(sid);
            if (staff != null && StringUtils.hasText(staff.getStaffName())) {
                names.add(staff.getStaffName().strip());
            }
        }
        if (StringUtils.hasText(request.getParticipants())) {
            for (String extra : request.getParticipants().split("[,，、]")) {
                if (StringUtils.hasText(extra)) {
                    names.add(extra.strip());
                }
            }
        }
        String mergedNames = String.join("、", names);
        if (mergedNames.length() > 300) {
            mergedNames = mergedNames.substring(0, 297) + "...";
        }
        request.setParticipants(mergedNames);
    }

    private List<Map<String, Object>> normalizeSimSteps(List<Map<String, Object>> simSteps) {
        if (simSteps == null || simSteps.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> list = new ArrayList<>();
        int idx = 1;
        for (Map<String, Object> row : simSteps) {
            if (row == null) {
                continue;
            }
            String name = str(row.get("name"));
            if (name.isEmpty()) {
                continue;
            }
            String st = str(row.get("status"));
            if (st.isEmpty()) {
                st = "PASS";
            }
            if (!VALID_SIM_STATUS.contains(st)) {
                throw new ServiceException("推演节点检核状态仅支持 PASS/ISSUE/SKIP");
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("no", row.get("no") instanceof Number n ? n.intValue() : idx);
            item.put("name", name);
            item.put("owner", str(row.get("owner")));
            item.put("duration", str(row.get("duration")));
            item.put("status", st);
            Object mins = row.get("actualMinutes");
            if (mins instanceof Number n) {
                item.put("actualMinutes", n.intValue());
            } else if (mins != null && StringUtils.hasText(mins.toString())) {
                try {
                    item.put("actualMinutes", Integer.parseInt(mins.toString().strip()));
                } catch (NumberFormatException ex) {
                    item.put("actualMinutes", null);
                }
            } else {
                item.put("actualMinutes", null);
            }
            item.put("note", str(row.get("note")));
            list.add(item);
            idx++;
        }
        return list;
    }

    private String str(Object value) {
        return value == null ? "" : value.toString().strip();
    }

    private String drillModeLabel(String mode) {
        return switch (mode == null ? "" : mode) {
            case "DESKTOP" -> "桌面模拟推演";
            case "TRAINING" -> "专题培训";
            default -> "现场演练";
        };
    }

    private String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PLANNED" -> "待开展";
            case "DONE" -> "已完成";
            case "CANCELED" -> "已取消";
            default -> status == null ? "" : status;
        };
    }

    private String rectifyStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PENDING" -> "待整改";
            case "DONE" -> "已整改";
            default -> "无需整改";
        };
    }

    private PlanDrill requireLocal(Long id) {
        PlanDrill drill = drillMapper.selectById(id);
        if (drill == null || !Objects.equals(support.currentOrgId(), drill.getOrgId())) {
            throw new ServiceException("演练计划不存在或无权操作");
        }
        return drill;
    }
}

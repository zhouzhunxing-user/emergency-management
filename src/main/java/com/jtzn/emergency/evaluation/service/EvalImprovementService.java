package com.jtzn.emergency.evaluation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.duty.entity.DutyAssuranceTask;
import com.jtzn.emergency.duty.mapper.DutyAssuranceTaskMapper;
import com.jtzn.emergency.duty.pojo.request.dutyAssurance.DutyAssuranceCreateRequest;
import com.jtzn.emergency.duty.pojo.response.dutyAssurance.DutyAssuranceVO;
import com.jtzn.emergency.duty.service.DutyAssuranceService;
import com.jtzn.emergency.duty.service.DutyNoticeService;
import com.jtzn.emergency.duty.support.DutyNoticeMessage;
import com.jtzn.emergency.evaluation.entity.EvalImprovement;
import com.jtzn.emergency.evaluation.entity.EvalTask;
import com.jtzn.emergency.evaluation.mapper.EvalImprovementMapper;
import com.jtzn.emergency.evaluation.mapper.EvalTaskMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.resource.service.TemplateService;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 评估改进建议转办为保障任务。
 */
@Service
@RequiredArgsConstructor
public class EvalImprovementService {

    private static final Set<String> TRANSFERABLE_STATUSES = Set.of("CONFIRMED", "REPORTED", "ARCHIVED");

    private final EvalImprovementMapper improvementMapper;
    private final EvalTaskMapper taskMapper;
    private final DutyAssuranceTaskMapper assuranceTaskMapper;
    private final DutyAssuranceService assuranceService;
    private final DutyNoticeService noticeService;
    private final TemplateService templateService;
    private final SysOrgMapper orgMapper;
    private final BizScope bizScope;

    public record ImprovementRequest(List<String> suggestions, Long ownerId,
                                     @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
                                     LocalDateTime dueAt) {
    }

    @Transactional(rollbackFor = Exception.class)
    public List<Map<String, Object>> transfer(Long taskId, ImprovementRequest request) {
        EvalTask task = requireConfirmedTask(taskId);
        if (request.suggestions() == null || request.suggestions().isEmpty()) {
            throw new ServiceException("请选择要转办的改进建议");
        }
        if (request.ownerId() == null) {
            throw new ServiceException("请选择责任人");
        }
        if (request.dueAt() == null) {
            throw new ServiceException("请选择完成时限");
        }
        for (String suggestion : request.suggestions()) {
            if (!StringUtils.hasText(suggestion)) {
                continue;
            }
            String text = suggestion.strip();
            DutyAssuranceCreateRequest create = new DutyAssuranceCreateRequest();
            create.setCategory("评估整改");
            create.setTitle(truncate("评估整改：" + text, 200));
            create.setDescription("来源：" + task.getTaskNo() + " " + task.getTitle() + "\n" + text);
            create.setPriority("NORMAL");
            create.setOwnerId(request.ownerId());
            create.setDueAt(request.dueAt());
            DutyAssuranceVO vo = assuranceService.create(create);
            EvalImprovement improvement = new EvalImprovement();
            improvement.setTaskId(taskId);
            improvement.setOrgId(task.getOrgId());
            improvement.setSuggestionText(text);
            improvement.setAssuranceTaskId(vo.getTask().getTaskId());
            improvement.setCreatedBy(bizScope.userId());
            improvement.setCreatedAt(LocalDateTime.now());
            improvementMapper.insert(improvement);
            notifyOwner(task, vo.getTask().getTaskId(), text, request);
        }
        return list(taskId);
    }

    public List<Map<String, Object>> list(Long taskId) {
        EvalTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new ServiceException("评估任务不存在");
        }
        bizScope.assertReadable(task.getOrgId());
        List<EvalImprovement> rows = improvementMapper.selectList(new LambdaQueryWrapper<EvalImprovement>()
                .eq(EvalImprovement::getTaskId, taskId)
                .orderByDesc(EvalImprovement::getImprovementId));
        List<Long> taskIds = rows.stream().map(EvalImprovement::getAssuranceTaskId)
                .filter(Objects::nonNull).toList();
        Map<Long, DutyAssuranceTask> tasks = taskIds.isEmpty() ? Map.of()
                : assuranceTaskMapper.selectBatchIds(taskIds).stream()
                .collect(Collectors.toMap(DutyAssuranceTask::getTaskId, item -> item, (a, b) -> a));
        List<Map<String, Object>> result = new ArrayList<>();
        for (EvalImprovement row : rows) {
            DutyAssuranceTask assurance = tasks.get(row.getAssuranceTaskId());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("improvementId", row.getImprovementId());
            item.put("suggestionText", row.getSuggestionText());
            item.put("assuranceTaskId", row.getAssuranceTaskId());
            item.put("assuranceTaskNo", assurance == null ? null : assurance.getTaskNo());
            item.put("assuranceTaskStatus", assurance == null ? null : assurance.getStatus());
            item.put("assuranceOwnerName", assurance == null ? null : assurance.getOwnerName());
            item.put("assuranceDueAt", assurance == null ? null : assurance.getDueAt());
            item.put("createdAt", row.getCreatedAt());
            result.add(item);
        }
        return result;
    }

    private void notifyOwner(EvalTask task, Long assuranceTaskId, String suggestion, ImprovementRequest request) {
        SysOrg org = orgMapper.selectById(task.getOrgId());
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("orgName", org == null ? "" : org.getOrgName());
        vars.put("taskTitle", suggestion.length() > 60 ? suggestion.substring(0, 60) + "…" : suggestion);
        vars.put("dueAt", request.dueAt().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
        String title = templateService.title(task.getOrgId(), "EVAL_IMPROVEMENT_CREATED", vars);
        if (!StringUtils.hasText(title)) {
            title = "有新的评估整改任务";
        }
        noticeService.push(DutyNoticeMessage.builder()
                .sceneCode("EVAL_IMPROVEMENT_CREATED")
                .orgId(task.getOrgId())
                .bizType("DUTY_ASSURANCE")
                .bizId(assuranceTaskId)
                .bizPath("/duty/assurance?scope=todo")
                .title(title)
                .content(templateService.content(task.getOrgId(), "EVAL_IMPROVEMENT_CREATED", vars))
                .dedupKey("EVAL_IMPROVEMENT:" + assuranceTaskId)
                .receiverIds(List.of(request.ownerId()))
                .build());
    }

    private EvalTask requireConfirmedTask(Long taskId) {        EvalTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new ServiceException("评估任务不存在");
        }
        if (!TRANSFERABLE_STATUSES.contains(task.getStatus())) {
            throw new ServiceException("评估任务确认后才能转办改进建议");
        }
        bizScope.assertLocalWrite();
        if (!Objects.equals(bizScope.currentOrgId(), task.getOrgId())) {
            throw new ServiceException("只能转办本机构评估任务的改进建议");
        }
        return task;
    }

    private String truncate(String text, int max) {
        return text.length() > max ? text.substring(0, max) : text;
    }
}

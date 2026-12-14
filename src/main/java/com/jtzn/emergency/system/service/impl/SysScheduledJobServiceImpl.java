package com.jtzn.emergency.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysScheduledJob;
import com.jtzn.emergency.system.entity.SysScheduledJobRun;
import com.jtzn.emergency.system.entity.SysScheduledJobState;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysScheduledJobMapper;
import com.jtzn.emergency.system.mapper.SysScheduledJobRunMapper;
import com.jtzn.emergency.system.mapper.SysScheduledJobStateMapper;
import com.jtzn.emergency.system.pojo.request.ScheduledJobSaveRequest;
import com.jtzn.emergency.system.pojo.response.ScheduledJobRunVO;
import com.jtzn.emergency.system.pojo.response.ScheduledJobVO;
import com.jtzn.emergency.system.scheduler.ScheduledJobEngine;
import com.jtzn.emergency.system.service.SysScheduledJobService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 统一可视化定时任务管理实现：严格多机构隔离 + 动态 RBAC 权限。
 * <p>
 * 目标机构永远由服务端决定：ORG 任务写当前机构覆盖行，GLOBAL 任务写 org_id = 0，
 * 系统默认模板（org_id = 0 的 ORG 任务行）任何机构都不得修改。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysScheduledJobServiceImpl implements SysScheduledJobService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final String GLOBAL_PERMISSION = "emg:config:job:global";
    private static final String SCOPE_ORG = "ORG";
    private static final String SCOPE_GLOBAL = "GLOBAL";
    private static final String TRIGGER_INTERVAL = "INTERVAL";
    private static final String TRIGGER_DAILY = "DAILY";
    private static final String TIME_PATTERN = "^([01]\\d|2[0-3]):[0-5]\\d$";
    private static final int DAILY_INTERVAL_MINUTES = 1440;
    private static final int MAX_INTERVAL_MINUTES = 10080;
    private static final int MAX_PAGE_SIZE = 100;

    private final SysScheduledJobMapper jobMapper;
    private final SysScheduledJobStateMapper stateMapper;
    private final SysScheduledJobRunMapper runMapper;
    private final SysOrgMapper orgMapper;
    private final BizScope bizScope;
    private final ScheduledJobEngine engine;

    @Override
    public List<ScheduledJobVO> list(String module, Integer enabled, String keyword) {
        Long orgId = bizScope.currentOrgId();
        boolean allowGlobal = allowGlobal();
        List<SysScheduledJob> all = jobMapper.selectList(new LambdaQueryWrapper<SysScheduledJob>()
                // 仅取平台模板行与当前机构覆盖行，避免全表拉取其他机构的覆盖配置
                .in(SysScheduledJob::getOrgId, List.of(0L, orgId))
                .orderByAsc(SysScheduledJob::getSortOrder)
                .orderByAsc(SysScheduledJob::getJobId));
        Map<String, SysScheduledJob> templates = new LinkedHashMap<>();
        Map<String, SysScheduledJob> overrides = new HashMap<>();
        for (SysScheduledJob job : all) {
            if (Long.valueOf(0L).equals(job.getOrgId())) {
                templates.putIfAbsent(job.getJobCode(), job);
            } else if (Objects.equals(orgId, job.getOrgId())) {
                overrides.put(job.getJobCode(), job);
            }
        }
        Map<String, SysScheduledJobState> states = new HashMap<>();
        for (SysScheduledJobState state : stateMapper.selectList(
                new LambdaQueryWrapper<SysScheduledJobState>()
                        .in(SysScheduledJobState::getOrgId, List.of(0L, orgId)))) {
            states.put(stateKey(state.getOrgId(), state.getJobCode()), state);
        }
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        String like = StringUtils.hasText(keyword) ? keyword.trim().toLowerCase() : null;
        List<ScheduledJobVO> result = new ArrayList<>();
        for (SysScheduledJob template : templates.values()) {
            boolean global = SCOPE_GLOBAL.equals(template.getScopeType());
            if (global && !allowGlobal) {
                continue;
            }
            boolean customized = !global && overrides.containsKey(template.getJobCode());
            SysScheduledJob effective = customized ? overrides.get(template.getJobCode()) : template;
            if (StringUtils.hasText(module) && !module.equals(effective.getModule())) {
                continue;
            }
            if (enabled != null && !enabled.equals(effective.getEnabled())) {
                continue;
            }
            if (like != null && !matchesKeyword(effective, like)) {
                continue;
            }
            Long stateOrgId = global ? 0L : orgId;
            result.add(toJobVO(effective, global ? Boolean.FALSE : customized,
                    states.get(stateKey(stateOrgId, effective.getJobCode())), now));
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void save(ScheduledJobSaveRequest request) {
        bizScope.assertLocalWrite();
        validateRequest(request);
        SysScheduledJob template = findTemplate(request.getJobCode());
        if (template == null) {
            throw new ServiceException("定时任务不存在");
        }
        int enabled = normalizeEnabled(request.getEnabled());
        String triggerType = request.getTriggerType();
        Integer intervalMinutes = TRIGGER_DAILY.equals(triggerType)
                ? DAILY_INTERVAL_MINUTES : request.getIntervalMinutes();
        String dailyTime = TRIGGER_DAILY.equals(triggerType) ? request.getDailyTime() : null;
        if (SCOPE_GLOBAL.equals(template.getScopeType())) {
            if (!allowGlobal()) {
                throw new AccessDeniedException("仅顶级机构的系统管理员可维护平台级任务");
            }
            // 平台级任务固定写入 org_id = 0，更新模板行本身
            template.setEnabled(enabled);
            template.setTriggerType(triggerType);
            template.setIntervalMinutes(intervalMinutes);
            template.setDailyTime(dailyTime);
            jobMapper.updateById(template);
            return;
        }
        // 机构任务写当前机构覆盖行，绝不修改 org_id = 0 系统模板
        jobMapper.upsertOrgOverride(bizScope.currentOrgId(), template.getJobCode(), template.getJobName(),
                template.getModule(), SCOPE_ORG, enabled, triggerType, intervalMinutes, dailyTime,
                template.getSortOrder(), template.getDescription(), bizScope.userId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reset(String jobCode) {
        bizScope.assertLocalWrite();
        SysScheduledJob template = findTemplate(jobCode);
        if (template == null) {
            throw new ServiceException("定时任务不存在");
        }
        if (SCOPE_GLOBAL.equals(template.getScopeType())) {
            throw new ServiceException("平台级任务不支持恢复默认");
        }
        jobMapper.deleteOrgOverride(bizScope.currentOrgId(), jobCode, bizScope.userId());
    }

    @Override
    public ScheduledJobRunVO run(String jobCode) {
        bizScope.assertLocalWrite();
        SysScheduledJob template = findTemplate(jobCode);
        if (template == null) {
            throw new ServiceException("定时任务不存在");
        }
        Long targetOrgId;
        SysScheduledJob effective;
        if (SCOPE_GLOBAL.equals(template.getScopeType())) {
            if (!allowGlobal()) {
                throw new AccessDeniedException("仅顶级机构的系统管理员可执行平台级任务");
            }
            targetOrgId = 0L;
            effective = template;
        } else {
            targetOrgId = bizScope.currentOrgId();
            SysScheduledJob override = findActiveOverride(targetOrgId, jobCode);
            effective = override == null ? template : override;
        }
        ScheduledJobRunVO vo;
        try {
            vo = engine.executeManual(effective, targetOrgId, bizScope.userId(), bizScope.userName());
        } catch (IllegalStateException ex) {
            throw new ServiceException(ex.getMessage());
        }
        vo.setOrgName(targetOrgId == 0L ? "平台" : bizScope.orgName(targetOrgId));
        return vo;
    }

    @Override
    public PageResult<ScheduledJobRunVO> runs(String jobCode, String status, Integer pageNum, Integer pageSize) {
        boolean allowGlobal = allowGlobal();
        List<Long> scope;
        if (StringUtils.hasText(jobCode)) {
            SysScheduledJob template = findTemplate(jobCode);
            if (template != null && SCOPE_GLOBAL.equals(template.getScopeType())) {
                if (!allowGlobal) {
                    throw new AccessDeniedException("仅顶级机构的系统管理员可查看平台级任务流水");
                }
                scope = List.of(0L);
            } else {
                scope = runScope(allowGlobal);
            }
        } else {
            scope = runScope(allowGlobal);
        }
        int num = pageNum == null || pageNum < 1 ? 1 : pageNum;
        int size = pageSize == null || pageSize < 1 ? 10 : Math.min(pageSize, MAX_PAGE_SIZE);
        LambdaQueryWrapper<SysScheduledJobRun> wrapper = new LambdaQueryWrapper<SysScheduledJobRun>()
                .in(SysScheduledJobRun::getOrgId, scope)
                .eq(StringUtils.hasText(jobCode), SysScheduledJobRun::getJobCode, jobCode)
                .eq(StringUtils.hasText(status), SysScheduledJobRun::getStatus, status)
                .orderByDesc(SysScheduledJobRun::getStartedAt)
                .orderByDesc(SysScheduledJobRun::getRunId);
        Page<SysScheduledJobRun> page = runMapper.selectPage(new Page<>(num, size), wrapper);
        Map<Long, String> orgNames = new HashMap<>();
        List<Long> orgIds = page.getRecords().stream()
                .map(SysScheduledJobRun::getOrgId)
                .filter(id -> id != null && id > 0L)
                .distinct()
                .collect(Collectors.toList());
        if (!orgIds.isEmpty()) {
            for (SysOrg org : orgMapper.selectBatchIds(orgIds)) {
                orgNames.put(org.getOrgId(), org.getOrgName());
            }
        }
        List<ScheduledJobRunVO> records = page.getRecords().stream()
                .map(run -> toRunVO(run, orgNames))
                .collect(Collectors.toList());
        return new PageResult<>(records, page.getTotal());
    }

    /**
     * 平台级任务权限：拥有 emg:config:job:global 且当前机构为顶级机构（parent_id = 0）。
     */
    private boolean allowGlobal() {
        if (!bizScope.hasPermission(GLOBAL_PERMISSION)) {
            return false;
        }
        SysOrg org = orgMapper.selectById(bizScope.currentOrgId());
        return org != null && Long.valueOf(0L).equals(org.getParentId());
    }

    private List<Long> runScope(boolean allowGlobal) {
        List<Long> scope = new ArrayList<>(bizScope.readableOrgIds());
        if (allowGlobal && !bizScope.includeChildren()) {
            scope.add(0L);
        }
        return scope;
    }

    private SysScheduledJob findTemplate(String jobCode) {
        if (!StringUtils.hasText(jobCode)) {
            return null;
        }
        return jobMapper.selectAnyByOrgAndCode(0L, jobCode);
    }

    private SysScheduledJob findActiveOverride(Long orgId, String jobCode) {
        SysScheduledJob row = jobMapper.selectAnyByOrgAndCode(orgId, jobCode);
        if (row == null || Integer.valueOf(1).equals(row.getDeleted())) {
            return null;
        }
        return row;
    }

    private boolean matchesKeyword(SysScheduledJob job, String lowerKeyword) {
        String name = job.getJobName() == null ? "" : job.getJobName().toLowerCase();
        String code = job.getJobCode() == null ? "" : job.getJobCode().toLowerCase();
        return name.contains(lowerKeyword) || code.contains(lowerKeyword);
    }

    private void validateRequest(ScheduledJobSaveRequest request) {
        String triggerType = request.getTriggerType();
        if (!TRIGGER_INTERVAL.equals(triggerType) && !TRIGGER_DAILY.equals(triggerType)) {
            throw new ServiceException("触发类型仅支持固定间隔或每日定时");
        }
        if (TRIGGER_INTERVAL.equals(triggerType)) {
            Integer interval = request.getIntervalMinutes();
            if (interval == null || interval < 1 || interval > MAX_INTERVAL_MINUTES) {
                throw new ServiceException("间隔分钟数须在 1~10080 之间");
            }
        }
        if (TRIGGER_DAILY.equals(triggerType)) {
            String dailyTime = request.getDailyTime();
            if (dailyTime == null || !dailyTime.matches(TIME_PATTERN)) {
                throw new ServiceException("每日执行时刻须为 HH:mm 格式");
            }
        }
        Integer enabled = request.getEnabled();
        if (enabled != null && enabled != 0 && enabled != 1) {
            throw new ServiceException("启用状态仅支持 0 或 1");
        }
    }

    private int normalizeEnabled(Integer enabled) {
        return enabled == null || enabled == 1 ? 1 : 0;
    }

    private ScheduledJobVO toJobVO(SysScheduledJob job, Boolean customized,
                                   SysScheduledJobState state, LocalDateTime now) {
        ScheduledJobVO vo = new ScheduledJobVO();
        vo.setJobCode(job.getJobCode());
        vo.setJobName(job.getJobName());
        vo.setDescription(job.getDescription());
        vo.setModule(job.getModule());
        vo.setScopeType(job.getScopeType());
        vo.setEnabled(job.getEnabled());
        vo.setTriggerType(job.getTriggerType());
        vo.setIntervalMinutes(job.getIntervalMinutes());
        vo.setDailyTime(job.getDailyTime());
        vo.setSortOrder(job.getSortOrder());
        vo.setCustomized(customized);
        vo.setNextRunAt(nextRunAt(job, state, now));
        if (state != null) {
            vo.setLastRunAt(state.getLastRunAt());
            vo.setLastTriggerSource(state.getLastTriggerSource());
            vo.setLastStatus(state.getLastStatus());
            vo.setLastAffectedCount(state.getLastAffectedCount());
            vo.setLastDurationMs(state.getLastDurationMs());
            vo.setLastMessage(state.getLastMessage());
        }
        return vo;
    }

    /**
     * 计算下次预计执行时间：固定间隔按上次自动执行 + 间隔滚动，每日定时按当天/次日目标时刻。
     */
    private LocalDateTime nextRunAt(SysScheduledJob job, SysScheduledJobState state, LocalDateTime now) {
        if (!Integer.valueOf(1).equals(job.getEnabled())) {
            return null;
        }
        if (TRIGGER_DAILY.equals(job.getTriggerType())) {
            if (!StringUtils.hasText(job.getDailyTime())) {
                return null;
            }
            LocalTime dailyTime;
            try {
                dailyTime = LocalTime.parse(job.getDailyTime());
            } catch (DateTimeParseException ex) {
                return null;
            }
            LocalDateTime todayTarget = LocalDateTime.of(now.toLocalDate(), dailyTime);
            boolean ranToday = state != null && state.getLastAutoRunAt() != null
                    && !state.getLastAutoRunAt().isBefore(todayTarget);
            if (ranToday) {
                return LocalDateTime.of(now.toLocalDate().plusDays(1), dailyTime);
            }
            return todayTarget.isBefore(now) ? now : todayTarget;
        }
        Integer interval = job.getIntervalMinutes();
        if (interval == null || interval <= 0) {
            return null;
        }
        if (state == null || state.getLastAutoRunAt() == null) {
            return now;
        }
        LocalDateTime next = state.getLastAutoRunAt().plusMinutes(interval);
        return next.isBefore(now) ? now : next;
    }

    private ScheduledJobRunVO toRunVO(SysScheduledJobRun run, Map<Long, String> orgNames) {
        ScheduledJobRunVO vo = new ScheduledJobRunVO();
        vo.setRunId(run.getRunId());
        vo.setOrgId(run.getOrgId());
        vo.setOrgName(run.getOrgId() != null && run.getOrgId() == 0L
                ? "平台" : orgNames.getOrDefault(run.getOrgId(), ""));
        vo.setJobCode(run.getJobCode());
        vo.setTriggerSource(run.getTriggerSource());
        vo.setStatus(run.getStatus());
        vo.setAffectedCount(run.getAffectedCount());
        vo.setDurationMs(run.getDurationMs());
        vo.setMessage(run.getMessage());
        vo.setStartedAt(run.getStartedAt());
        vo.setFinishedAt(run.getFinishedAt());
        vo.setOperatorId(run.getOperatorId());
        vo.setOperatorName(run.getOperatorName());
        return vo;
    }

    private static String stateKey(Long orgId, String jobCode) {
        return orgId + ":" + jobCode;
    }
}

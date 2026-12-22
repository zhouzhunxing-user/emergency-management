package com.jtzn.emergency.duty.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.duty.entity.DutyPatrolCamera;
import com.jtzn.emergency.duty.entity.DutyPatrolPlan;
import com.jtzn.emergency.duty.entity.DutyPatrolPoint;
import com.jtzn.emergency.duty.mapper.DutyPatrolCameraMapper;
import com.jtzn.emergency.duty.mapper.DutyPatrolPlanMapper;
import com.jtzn.emergency.duty.mapper.DutyPatrolPointMapper;
import com.jtzn.emergency.duty.pojo.request.dutyConfig.DutyPatrolPlanRequest;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 巡查计划配置只修改本级，已生成的任务继续使用自己的标准快照。 */
@Service
@RequiredArgsConstructor
public class DutyPatrolPlanService {
    private final BizScope bizScope;
    private final DutyPatrolPlanMapper planMapper;
    private final DutyPatrolPointMapper pointMapper;
    private final SysUserMapper userMapper;
    private final SysOrgMapper orgMapper;
    private final DutyPatrolCameraMapper cameraMapper;

    public record PlanRow(DutyPatrolPlan plan, String ownerName, boolean ownerAvailable,
                          String cameraName, boolean cameraAvailable) { }
    public record CameraOption(Long id, String name, String pointName, String videoSource) { }
    public record OwnerOption(Long id, String name) { }

    public List<PlanRow> list() {
        Long org = currentOrg();
        List<DutyPatrolPlan> plans = planMapper.selectList(Wrappers.<DutyPatrolPlan>lambdaQuery()
                .eq(DutyPatrolPlan::getOrgId, org).orderByDesc(DutyPatrolPlan::getPlanId));
        if (plans.isEmpty()) return List.of();
        Map<Long, SysUser> owners = userMapper.selectBatchIds(plans.stream().map(DutyPatrolPlan::getOwnerId)
                        .distinct().toList()).stream().collect(Collectors.toMap(SysUser::getUserId, Function.identity()));
        Map<Long, CameraOption> cameras = cameras().stream()
                .collect(Collectors.toMap(CameraOption::id, Function.identity()));
        return plans.stream().map(plan -> {
            SysUser owner = owners.get(plan.getOwnerId());
            boolean sameOrg = owner != null && Objects.equals(owner.getOrgId(), org);
            CameraOption camera = cameras.get(plan.getCameraId());
            return new PlanRow(plan, sameOrg ? owner.getNickName() : null, validOwner(owner, org),
                    camera == null ? null : camera.name(), plan.getCameraId() == null || camera != null);
        }).toList();
    }

    public List<OwnerOption> owners() {
        Long org = currentOrg();
        return userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                        .select(SysUser::getUserId, SysUser::getNickName, SysUser::getUsername)
                        .eq(SysUser::getOrgId, org).eq(SysUser::getStatus, 1)
                        .orderByAsc(SysUser::getNickName).orderByAsc(SysUser::getUserId)).stream()
                .map(user -> new OwnerOption(user.getUserId(), user.getNickName() + "（" + user.getUsername() + "）"))
                .toList();
    }

    public List<CameraOption> cameras() {
        return cameraMapper.selectList(Wrappers.<DutyPatrolCamera>lambdaQuery()
                        .eq(DutyPatrolCamera::getOrgId, currentOrg()).orderByAsc(DutyPatrolCamera::getCameraCode))
                .stream().map(camera -> new CameraOption(camera.getCameraId(), camera.getCameraName(),
                        camera.getPointName(), camera.getVideoSource())).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(Long id, DutyPatrolPlanRequest request) {
        Long org = currentOrg();
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false)) {
            throw new AccessDeniedException("含下级监管视图只读，请切换为本级后再操作");
        }
        // 串行化同机构计划编辑，避免两个请求同时通过冲突检查。
        if (orgMapper.selectOne(Wrappers.<SysOrg>lambdaQuery().select(SysOrg::getOrgId)
                .eq(SysOrg::getOrgId, org).eq(SysOrg::getStatus, 1).last("FOR UPDATE")) == null) {
            throw new ServiceException("当前机构不可用");
        }
        DutyPatrolPlan plan = id == null ? new DutyPatrolPlan() : planMapper.selectOne(
                Wrappers.<DutyPatrolPlan>lambdaQuery().eq(DutyPatrolPlan::getOrgId, org)
                        .eq(DutyPatrolPlan::getPlanId, id).last("FOR UPDATE"));
        if (plan == null) throw new ServiceException("本级巡查计划不存在");
        if (Boolean.TRUE.equals(request.enabled()) && !validOwner(userMapper.selectById(request.ownerId()), org)) {
            throw new ServiceException("启用计划时，执行人必须是本级有效用户");
        }
        if (!Objects.equals(plan.getOwnerId(), request.ownerId())
                && !validOwner(userMapper.selectById(request.ownerId()), org)) {
            throw new ServiceException("执行人必须是本级有效用户");
        }
        boolean weekly = "WEEKLY".equals(request.frequency());
        if (weekly && request.weekday() == null) throw new ServiceException("请选择每周巡查日");
        if (Boolean.TRUE.equals(request.enabled())) assertNoConflict(org, id, request, weekly);
        // 视频巡查以摄像点位为准，强制不关联现场标准点位
        Long pointId = request.cameraId() == null ? request.pointId() : null;
        DutyPatrolPoint point = pointId == null ? null : pointMapper.selectOne(
                Wrappers.<DutyPatrolPoint>lambdaQuery()
                        .eq(DutyPatrolPoint::getPointId, pointId).eq(DutyPatrolPoint::getOrgId, org));
        if (pointId != null && point == null) throw new ServiceException("标准点位不存在或无权维护");
        if (point != null && !Integer.valueOf(1).equals(point.getStatus())) {
            throw new ServiceException("所选标准点位已停用");
        }
        String pointName = point == null ? resolvePoint(org, plan, request) : point.getPointName();
        plan.setOrgId(org);
        plan.setPlanName(request.planName().trim());
        plan.setPointId(pointId);
        plan.setPointName(pointName);
        plan.setCameraId(request.cameraId());
        plan.setChecklist(normalizeChecklist(request.checklist()));
        plan.setOwnerId(request.ownerId());
        plan.setFrequency(request.frequency());
        plan.setWeekday(weekly ? request.weekday() : 0);
        plan.setPlanAt(request.planAt());
        plan.setStartsOn(request.startsOn());
        plan.setEnabled(request.enabled());
        if (id == null) planMapper.insert(plan); else planMapper.updateById(plan);
        return plan.getPlanId();
    }

    private void assertNoConflict(Long org, Long id, DutyPatrolPlanRequest request, boolean weekly) {
        long count = planMapper.selectCount(Wrappers.<DutyPatrolPlan>lambdaQuery()
                .eq(DutyPatrolPlan::getOrgId, org).eq(DutyPatrolPlan::getEnabled, true)
                .eq(DutyPatrolPlan::getOwnerId, request.ownerId()).eq(DutyPatrolPlan::getPlanAt, request.planAt())
                .ne(id != null, DutyPatrolPlan::getPlanId, id)
                .and(weekly, q -> q.eq(DutyPatrolPlan::getFrequency, "DAILY")
                        .or().eq(DutyPatrolPlan::getWeekday, request.weekday())));
        if (count > 0) throw new ServiceException("该执行人在同一派发时刻已有重叠的启用计划，请调整执行人或时间");
    }

    private String resolvePoint(Long org, DutyPatrolPlan plan, DutyPatrolPlanRequest request) {
        if (request.cameraId() == null) {
            if (!StringUtils.hasText(request.pointName())) throw new ServiceException("请填写现场巡查地点");
            return request.pointName().strip();
        }
        DutyPatrolCamera camera = cameraMapper.selectOne(Wrappers.<DutyPatrolCamera>lambdaQuery()
                .eq(DutyPatrolCamera::getCameraId, request.cameraId()).eq(DutyPatrolCamera::getOrgId, org));
        if (camera != null) return camera.getPointName();
        if (!request.enabled() && Objects.equals(plan.getCameraId(), request.cameraId())) return plan.getPointName();
        throw new ServiceException("请选择本级有效摄像点位");
    }

    static String normalizeChecklist(String raw) {
        List<String> lines = raw.lines().map(String::strip).filter(line -> !line.isBlank()).toList();
        if (lines.isEmpty() || lines.size() > 20 || lines.stream().anyMatch(line -> line.length() > 150)
                || lines.stream().distinct().count() != lines.size()) {
            throw new ServiceException("请填写 1–20 条不重复的检查项，每项不超过 150 字");
        }
        return String.join("\n", lines);
    }

    static boolean validOwner(SysUser user, Long org) {
        return user != null && Objects.equals(user.getOrgId(), org) && Integer.valueOf(1).equals(user.getStatus());
    }

    private Long currentOrg() {
        // 统一委托 BizScope
        return bizScope.currentOrgId();
    }
}

package com.jtzn.emergency.duty.service.impl;

import static com.jtzn.emergency.duty.support.DutyTime.BUSINESS_ZONE;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.approval.ApprovalCommand;
import com.jtzn.emergency.common.approval.ApprovalEngineService;
import com.jtzn.emergency.common.approval.ApprovalInstance;
import com.jtzn.emergency.common.approval.ApprovalPort;
import com.jtzn.emergency.common.approval.ApprovalStartCommand;
import com.jtzn.emergency.common.file.AttachmentSecurityPolicy;
import com.jtzn.emergency.common.file.FileStorageService;
import com.jtzn.emergency.duty.entity.DutyHandoverItem;
import com.jtzn.emergency.duty.entity.DutyPatrolAttachment;
import com.jtzn.emergency.duty.entity.DutyPatrolTask;
import com.jtzn.emergency.duty.entity.DutyPatrolCamera;
import com.jtzn.emergency.duty.entity.DutyPatrolPoint;
import com.jtzn.emergency.duty.mapper.DutyPatrolPointMapper;
import com.jtzn.emergency.duty.mapper.DutyPatrolPlanMapper;
import com.jtzn.emergency.resource.entity.ResourceWarehouse;
import com.jtzn.emergency.resource.mapper.ResourceWarehouseMapper;
import com.jtzn.emergency.duty.mapper.DutyHandoverItemMapper;
import com.jtzn.emergency.duty.mapper.DutyPatrolAttachmentMapper;
import com.jtzn.emergency.duty.mapper.DutyPatrolCameraMapper;
import com.jtzn.emergency.duty.mapper.DutyPatrolReviewLogMapper;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.mapper.DutyPatrolTaskMapper;
import com.jtzn.emergency.duty.mapper.DutyRecordMapper;
import com.jtzn.emergency.duty.entity.DutyPatrolReviewLog;
import com.jtzn.emergency.system.log.OperationLogRecorder;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolReviewRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyPatrolCameraVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyPatrolStatsVO;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolAssignRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolCompleteRequest;
import com.jtzn.emergency.system.service.OrgScopeService;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolCreateRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolQueryRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolReportRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordSourceCommand;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyPatrolAttachmentVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyPatrolTaskVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordVO;
import com.jtzn.emergency.duty.service.DutyPatrolService;
import com.jtzn.emergency.duty.service.DutyRecordService;
import com.jtzn.emergency.duty.support.DutyShiftResolver;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 日常巡查服务实现：巡查任务与异常上报在这一页完成，上报后同步生成台账记录。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class DutyPatrolServiceImpl implements DutyPatrolService {

    private static final String PERM_REPORT = "emg:duty:patrol:report";
    private static final String PERM_MANAGE = "emg:duty:patrol:create";
    private static final DateTimeFormatter EXTRA_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final Set<String> VIDEO_QUALITIES = Set.of("CLEAR", "BLURRY", "STUTTER", "OFFLINE");
    private static final Set<String> VIDEO_ISSUES = Set.of("TRAFFIC", "CONGESTION", "ACCIDENT", "CAMERA", "OTHER");

    private final DutyPatrolTaskMapper taskMapper;
    private final DutyPatrolCameraMapper cameraMapper;
    private final DutyPatrolReviewLogMapper reviewMapper;
    private final DutyRecordMapper recordMapper;
    private final DutyRecordService recordService;
    private final SysUserRoleMapper userRoleMapper;
    private final SysUserMapper userMapper;
    private final OrgScopeService orgScopeService;
    private final DutyPatrolAttachmentMapper attachmentMapper;
    private final FileStorageService fileStorageService;
    private final ApprovalPort approvalPort;
    private final DutyShiftResolver shiftResolver;
    private final DutyPatrolPointMapper pointMapper;
    private final DutyPatrolPlanMapper planMapper;
    private final ResourceWarehouseMapper warehouseMapper;

    @Autowired(required = false)
    private ApprovalEngineService approvalEngineService;

    @Autowired(required = false)
    private DutyHandoverItemMapper handoverItemMapper;

    @Autowired(required = false)
    private OperationLogRecorder operationLogRecorder;

    @Override
    public List<DutyPatrolTaskVO> list(DutyPatrolQueryRequest param) {
        DutyPatrolQueryRequest safeParam = param == null ? new DutyPatrolQueryRequest() : param;
        boolean byShift = safeParam.getShiftDate() != null || safeParam.getShiftId() != null;
        LocalDate date = safeParam.getDate() == null ? LocalDate.now(BUSINESS_ZONE) : safeParam.getDate();
        LambdaQueryWrapper<DutyPatrolTask> wrapper = new LambdaQueryWrapper<DutyPatrolTask>()
                .in(DutyPatrolTask::getOrgId, readableOrgIds())
                .eq(safeParam.getShiftDate() != null, DutyPatrolTask::getShiftDate, safeParam.getShiftDate())
                .eq(safeParam.getShiftId() != null, DutyPatrolTask::getShiftId, safeParam.getShiftId())
                .ge(!byShift, DutyPatrolTask::getPlanTime, date.atStartOfDay())
                .lt(!byShift, DutyPatrolTask::getPlanTime, date.plusDays(1).atStartOfDay())
                .orderByAsc(DutyPatrolTask::getPlanTime)
                .orderByAsc(DutyPatrolTask::getTaskId);
        List<DutyPatrolTask> tasks = taskMapper.selectList(wrapper);
        Map<Long, DutyRecord> records = loadRecords(tasks);
        Long userId = requireUserId();
        return tasks.stream().map(task -> {
                    DutyPatrolTaskVO vo = toVO(task, records.get(task.getRecordId()));
                    vo.setExecutable("TODO".equals(task.getTaskStatus())
                            && !SecurityUtils.getCurrentIncludeChildren().orElse(false)
                            && approvedForExecution(task) && canExecute(task, userId));
                    vo.setReviewable("PENDING".equals(task.getPlanReviewStatus())
                            && !SecurityUtils.getCurrentIncludeChildren().orElse(false)
                            && SecurityUtils.hasAuthority("emg:duty:patrol:review"));
                    return vo;
                })
                .filter(task -> !StringUtils.hasText(safeParam.getTaskStatus())
                        || safeParam.getTaskStatus().equals(task.getTaskStatus()))
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyPatrolTaskVO create(DutyPatrolCreateRequest request) {
        assertLocalView();
        Long orgId = requireCurrentOrgId();
        assertManager();
        DutyPatrolTask task = new DutyPatrolTask();
        task.setOrgId(orgId);
        applyPlan(task, request);
        task.setPlanReviewStatus("PENDING");
        task.setTaskStatus("TODO");
        taskMapper.insert(task);
        Long actor = requireUserId();
        appendReview(task, "SUBMIT", "创建任务并提交审批", actor);
        SysUser operator = userMapper.selectById(actor);
        if (approvalEngineService != null) {
            approvalEngineService.startInstance(ApprovalStartCommand.builder()
                    .orgId(task.getOrgId())
                    .bizType("PATROL_PLAN")
                    .bizId(task.getTaskId())
                    .bizNo("XC-" + task.getTaskId())
                    .bizTitle(task.getPointName())
                    .applicantId(actor)
                    .applicantName(operator == null ? null : operator.getNickName())
                    .fromStatus(null)
                    .routePath(patrolRoutePath(task))
                    .remark("创建任务并提交审批")
                    .build());
            DutyPatrolTask latest = taskMapper.selectById(task.getTaskId());
            return toVO(latest == null ? task : latest, null);
        }
        approvalPort.submit(ApprovalCommand.builder()
                .orgId(task.getOrgId())
                .bizType("PATROL_PLAN")
                .bizId(task.getTaskId())
                .bizNo("XC-" + task.getTaskId())
                .bizTitle(task.getPointName())
                .fromStatus(null)
                .toStatus("PENDING")
                .operatorId(actor)
                .operatorName(operator == null ? null : operator.getNickName())
                .remark("创建任务并提交审批")
                .build());
        return toVO(task, null);
    }

    /**
     * 按计划时间补齐班次软归属快照。
     */
    private void fillShift(DutyPatrolTask task) {
        DutyShiftResolver.ResolvedShift shift =
                shiftResolver.resolve(task.getOrgId(), task.getPlanTime(), null);
        task.setShiftId(shift.shiftId());
        task.setShiftDate(shift.shiftDate());
        task.setShiftName(shift.shiftName());
    }

    private void applyPlan(DutyPatrolTask task, DutyPatrolCreateRequest request) {
        Long orgId = task.getOrgId();
        SysUser owner = request.getOwnerId() == null ? null : requireOwner(request.getOwnerId(), orgId);
        DutyPatrolCamera camera = request.getCameraId() == null ? null : cameraMapper.selectOne(
                new LambdaQueryWrapper<DutyPatrolCamera>().eq(DutyPatrolCamera::getCameraId, request.getCameraId())
                        .eq(DutyPatrolCamera::getOrgId, orgId));
        if (request.getCameraId() != null && camera == null) throw new ServiceException("摄像机不属于当前机构");
        DutyPatrolPoint point = request.getPointId() == null ? null : requirePoint(request.getPointId(), orgId);
        if (point != null && !Integer.valueOf(1).equals(point.getStatus())) {
            throw new ServiceException("所选标准点位已停用");
        }
        if (camera != null) {
            // 视频巡查以摄像机点位为准，强制不关联现场标准点位
            task.setPointId(null);
            task.setPointName(camera.getPointName());
        } else if (point != null) {
            task.setPointId(point.getPointId());
            task.setPointName(point.getPointName());
        } else {
            if (!StringUtils.hasText(request.getPointName())) {
                throw new ServiceException("请填写巡查点位或选择标准点位");
            }
            task.setPointId(null);
            task.setPointName(request.getPointName().trim());
        }
        task.setCameraCode(camera == null ? null : camera.getCameraCode());
        task.setCameraName(camera == null ? null : camera.getCameraName());
        task.setVideoSource(camera == null ? null : camera.getVideoSource());
        task.setPlaybackPath(camera == null ? null : camera.getPlaybackPath());
        task.setPatrolItem(request.getPatrolItem());
        task.setPlanTime(request.getPlanTime());
        fillShift(task);
        task.setOwnerId(owner == null ? null : owner.getUserId());
        task.setOwnerName(owner == null ? null : owner.getNickName());
        String priority = StringUtils.hasText(request.getPriority()) ? request.getPriority() : "NORMAL";
        if (!Set.of("LOW", "NORMAL", "HIGH", "URGENT").contains(priority)) {
            throw new ServiceException("优先级无效");
        }
        task.setPriority(priority);
    }

    @Override
    public List<DutyPatrolCameraVO> cameras() {
        return cameraMapper.selectList(new LambdaQueryWrapper<DutyPatrolCamera>()
                .in(DutyPatrolCamera::getOrgId, readableOrgIds())
                .orderByAsc(DutyPatrolCamera::getOrgId, DutyPatrolCamera::getCameraCode)).stream()
                .map(c -> new DutyPatrolCameraVO(c.getCameraId(), c.getOrgId(), c.getCameraCode(), c.getCameraName(),
                        c.getPointName(), c.getVideoSource(), safePlaybackPath(c.getPlaybackPath()),
                        c.getConnectionStatus(), c.getCreateTime(), c.getUpdateTime(),
                        c.getWarehouseId(), c.getLongitude(), c.getLatitude())).toList();
    }

    @Override
    public List<DutyPatrolPoint> points() {
        return pointMapper.selectList(new LambdaQueryWrapper<DutyPatrolPoint>()
                .in(DutyPatrolPoint::getOrgId, readableOrgIds())
                .orderByAsc(DutyPatrolPoint::getOrgId)
                .orderByAsc(DutyPatrolPoint::getPointId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyPatrolPoint savePoint(Long pointId, DutyPatrolPoint request) {
        assertLocalView();
        Long orgId = requireCurrentOrgId();
        if (request == null || !StringUtils.hasText(request.getPointName())) {
            throw new ServiceException("请填写点位名称");
        }
        validateCoordinatePair(request.getLongitude(), request.getLatitude());
        String pointType = StringUtils.hasText(request.getPointType()) ? request.getPointType().strip() : "FIELD";
        if (!Set.of("FIELD", "FACILITY").contains(pointType)) {
            throw new ServiceException("点位类型无效");
        }
        validateWarehouse(orgId, request.getWarehouseId());
        Integer status = request.getStatus() == null ? 1 : request.getStatus();
        if (!Set.of(0, 1).contains(status)) {
            throw new ServiceException("点位状态无效");
        }
        DutyPatrolPoint entity;
        if (pointId == null) {
            entity = new DutyPatrolPoint();
            entity.setOrgId(orgId);
        } else {
            entity = requirePoint(pointId, orgId);
        }
        entity.setPointName(request.getPointName().strip());
        entity.setPointType(pointType);
        entity.setWarehouseId(request.getWarehouseId());
        entity.setAddress(StringUtils.hasText(request.getAddress()) ? request.getAddress().strip() : null);
        entity.setLongitude(request.getLongitude());
        entity.setLatitude(request.getLatitude());
        entity.setStatus(status);
        entity.setRemark(StringUtils.hasText(request.getRemark()) ? request.getRemark().strip() : null);
        if (pointId == null) {
            pointMapper.insert(entity);
        } else {
            pointMapper.updateById(entity);
        }
        return entity;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePoint(Long pointId) {
        assertLocalView();
        Long orgId = requireCurrentOrgId();
        requirePoint(pointId, orgId);
        Long referenced = planMapper.selectCount(new LambdaQueryWrapper<com.jtzn.emergency.duty.entity.DutyPatrolPlan>()
                .eq(com.jtzn.emergency.duty.entity.DutyPatrolPlan::getPointId, pointId)
                .eq(com.jtzn.emergency.duty.entity.DutyPatrolPlan::getEnabled, true));
        if (referenced != null && referenced > 0) {
            throw new ServiceException("该点位已被启用中的巡查计划引用，不能删除");
        }
        pointMapper.deleteById(pointId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyPatrolCamera saveCamera(Long cameraId, DutyPatrolCamera request) {
        assertLocalView();
        Long orgId = requireCurrentOrgId();
        if (request == null || !StringUtils.hasText(request.getCameraCode())
                || !StringUtils.hasText(request.getCameraName()) || !StringUtils.hasText(request.getPointName())) {
            throw new ServiceException("请填写点位编号、摄像机名称与点位名称");
        }
        String cameraCode = request.getCameraCode().strip();
        String videoSource = StringUtils.hasText(request.getVideoSource()) ? request.getVideoSource().strip() : "DEMO";
        if (!Set.of("DEMO", "EXTERNAL").contains(videoSource)) {
            throw new ServiceException("视频来源无效");
        }
        String connectionStatus = StringUtils.hasText(request.getConnectionStatus())
                ? request.getConnectionStatus().strip() : "UNKNOWN";
        if (!Set.of("ONLINE", "OFFLINE", "UNKNOWN").contains(connectionStatus)) {
            throw new ServiceException("连接状态无效");
        }
        validateCoordinatePair(request.getLongitude(), request.getLatitude());
        validateWarehouse(orgId, request.getWarehouseId());
        // 唯一键 uk_duty_patrol_camera_code 不含 deleted，查重必须覆盖已逻辑删除行
        long exists = cameraMapper.countByCameraCodeIncludingDeleted(orgId, cameraCode,
                cameraId == null ? -1L : cameraId);
        if (exists > 0) {
            throw new ServiceException("当前机构已存在相同点位编号");
        }
        DutyPatrolCamera entity;
        if (cameraId == null) {
            entity = new DutyPatrolCamera();
            entity.setOrgId(orgId);
        } else {
            entity = cameraMapper.selectOne(new LambdaQueryWrapper<DutyPatrolCamera>()
                    .eq(DutyPatrolCamera::getCameraId, cameraId)
                    .eq(DutyPatrolCamera::getOrgId, orgId));
            if (entity == null) {
                throw new ServiceException("视频点位不存在或无权维护");
            }
        }
        entity.setCameraCode(cameraCode);
        entity.setCameraName(request.getCameraName().strip());
        entity.setPointName(request.getPointName().strip());
        entity.setVideoSource(videoSource);
        entity.setPlaybackPath(StringUtils.hasText(request.getPlaybackPath())
                ? request.getPlaybackPath().strip() : null);
        entity.setConnectionStatus(connectionStatus);
        entity.setWarehouseId(request.getWarehouseId());
        entity.setLongitude(request.getLongitude());
        entity.setLatitude(request.getLatitude());
        if (cameraId == null) {
            cameraMapper.insert(entity);
        } else {
            cameraMapper.updateById(entity);
        }
        return entity;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCamera(Long cameraId) {
        assertLocalView();
        Long orgId = requireCurrentOrgId();
        DutyPatrolCamera camera = cameraMapper.selectOne(new LambdaQueryWrapper<DutyPatrolCamera>()
                .eq(DutyPatrolCamera::getCameraId, cameraId)
                .eq(DutyPatrolCamera::getOrgId, orgId));
        if (camera == null) {
            throw new ServiceException("视频点位不存在或无权维护");
        }
        Long referenced = planMapper.selectCount(new LambdaQueryWrapper<com.jtzn.emergency.duty.entity.DutyPatrolPlan>()
                .eq(com.jtzn.emergency.duty.entity.DutyPatrolPlan::getCameraId, cameraId)
                .eq(com.jtzn.emergency.duty.entity.DutyPatrolPlan::getEnabled, true));
        if (referenced != null && referenced > 0) {
            throw new ServiceException("该视频点位已被启用中的巡查计划引用，不能删除");
        }
        // 先释放编号再逻辑删除，避免同编号重建撞唯一键
        cameraMapper.releaseCameraCode(cameraId);
        cameraMapper.deleteById(cameraId);
    }

    /**
     * 取本机构点位。
     *
     * @param pointId 点位ID
     * @param orgId   机构ID
     * @return 标准点位
     */
    private DutyPatrolPoint requirePoint(Long pointId, Long orgId) {
        DutyPatrolPoint point = pointId == null ? null : pointMapper.selectOne(
                new LambdaQueryWrapper<DutyPatrolPoint>()
                        .eq(DutyPatrolPoint::getPointId, pointId)
                        .eq(DutyPatrolPoint::getOrgId, orgId));
        if (point == null) {
            throw new ServiceException("标准点位不存在或无权维护");
        }
        return point;
    }

    /**
     * 可选挂载仓库必须是本机构启用仓库。
     *
     * @param orgId       机构ID
     * @param warehouseId 仓库ID
     */
    private void validateWarehouse(Long orgId, Long warehouseId) {
        if (warehouseId == null) {
            return;
        }
        ResourceWarehouse warehouse = warehouseMapper.selectOne(new LambdaQueryWrapper<ResourceWarehouse>()
                .eq(ResourceWarehouse::getWarehouseId, warehouseId)
                .eq(ResourceWarehouse::getOrgId, orgId)
                .eq(ResourceWarehouse::getStatus, 1));
        if (warehouse == null) {
            throw new ServiceException("挂载仓库不存在或已停用");
        }
    }

    /**
     * 经纬度必须成对填写且在有效范围内。
     *
     * @param longitude 经度
     * @param latitude  纬度
     */
    private void validateCoordinatePair(java.math.BigDecimal longitude, java.math.BigDecimal latitude) {
        if ((longitude == null) != (latitude == null)) {
            throw new ServiceException("经纬度须成对填写");
        }
        if (longitude == null) {
            return;
        }
        if (longitude.abs().compareTo(java.math.BigDecimal.valueOf(180)) > 0
                || latitude.abs().compareTo(java.math.BigDecimal.valueOf(90)) > 0) {
            throw new ServiceException("经纬度超出有效范围");
        }
    }

    @Override
    public List<DutyPatrolReviewLog> reviewHistory(Long taskId) {
        return reviewMapper.selectList(new LambdaQueryWrapper<DutyPatrolReviewLog>()
                .eq(DutyPatrolReviewLog::getTaskId, taskId).in(DutyPatrolReviewLog::getOrgId, readableOrgIds())
                .orderByAsc(DutyPatrolReviewLog::getLogId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyPatrolTaskVO review(Long taskId, DutyPatrolReviewRequest request) {
        DutyPatrolTask task = getRequiredTask(taskId);
        // 权限已由 Controller 的 emg:duty:patrol:review 校验，这里只校验本机构可写，避免自定义审批角色被误拦
        assertLocalView();
        if (!"TODO".equals(task.getTaskStatus())) throw new ServiceException("任务已执行");
        Long actor = requireUserId();
        String action = request.action();
        String remark = request.remark() == null ? "" : request.remark().strip();
        switch (action) {
            case "SUBMIT" -> {
                if (!"RETURNED".equals(task.getPlanReviewStatus())) throw new ServiceException("仅可重新提交已退回的任务");
                if (request.revision() != null) applyPlan(task, request.revision());
                task.setPlanReviewStatus("PENDING");
                DutyPatrolReviewLog entry = appendReview(task, action, remark, actor);
                task.setPlanReviewBy(actor);
                task.setPlanReviewName(entry.getActorName());
                task.setPlanReviewAt(LocalDateTime.now(BUSINESS_ZONE));
                task.setPlanReviewRemark(remark);
                taskMapper.updateById(task);
                if (approvalEngineService != null) {
                    approvalEngineService.startInstance(ApprovalStartCommand.builder()
                            .orgId(task.getOrgId())
                            .bizType("PATROL_PLAN")
                            .bizId(task.getTaskId())
                            .bizNo("XC-" + task.getTaskId())
                            .bizTitle(task.getPointName())
                            .applicantId(actor)
                            .applicantName(entry.getActorName())
                            .fromStatus("RETURNED")
                            .routePath(patrolRoutePath(task))
                            .remark(remark.isEmpty() ? "重新提交审批" : remark)
                            .build());
                } else {
                    writePatrolPlanApproval(task, action, remark, actor);
                }
                DutyPatrolTask latest = taskMapper.selectById(taskId);
                return toVO(latest == null ? task : latest, null);
            }
            case "APPROVED", "RETURNED" -> {
                if (!"PENDING".equals(task.getPlanReviewStatus())) throw new ServiceException("仅可审批待审核任务");
                ApprovalInstance handled = approvalEngineService == null ? null : ("APPROVED".equals(action)
                        ? approvalEngineService.approveByBiz("PATROL_PLAN", taskId, remark)
                        : approvalEngineService.rejectByBiz("PATROL_PLAN", taskId, remark));
                if (handled == null) {
                    // 兼容升级前存量待审任务
                    if ("RETURNED".equals(action) && remark.isEmpty()) throw new ServiceException("请填写退回原因");
                    task.setPlanReviewStatus(action);
                    DutyPatrolReviewLog entry = appendReview(task, action, remark, actor);
                    task.setPlanReviewBy(actor);
                    task.setPlanReviewName(entry.getActorName());
                    task.setPlanReviewAt(LocalDateTime.now(BUSINESS_ZONE));
                    task.setPlanReviewRemark(remark);
                    taskMapper.updateById(task);
                    writePatrolPlanApproval(task, action, remark, actor);
                }
                DutyPatrolTask latest = taskMapper.selectById(taskId);
                return toVO(latest == null ? task : latest, null);
            }
            default -> throw new ServiceException("未知审批动作");
        }
    }

    /** 统一审批引擎回调：更新日常巡查任务审批结果。 */
    @Transactional(rollbackFor = Exception.class)
    public void onApprovalDecision(Long orgId, Long taskId, String status, Long operatorId, String operatorName, String remark) {
        DutyPatrolTask task = taskMapper.selectById(taskId);
        if (task == null || !Objects.equals(task.getOrgId(), orgId) || !"TODO".equals(task.getTaskStatus())) {
            return;
        }
        task.setPlanReviewStatus(status);
        task.setPlanReviewBy(operatorId);
        task.setPlanReviewName(operatorName);
        task.setPlanReviewAt(LocalDateTime.now(BUSINESS_ZONE));
        task.setPlanReviewRemark(remark);
        taskMapper.updateById(task);
        appendReview(task, status, remark, operatorId);
    }

    /**
     * 巡查方案统一审批留痕（bizType = PATROL_PLAN）：提交记 SUBMIT、通过记 APPROVE、退回记 REJECT。
     *
     * @param task   巡查任务（承载方案审批状态）
     * @param action 审批动作
     * @param remark 审批意见
     * @param actor  操作人
     */
    private void writePatrolPlanApproval(DutyPatrolTask task, String action, String remark, Long actor) {
        String from = "SUBMIT".equals(action) ? "RETURNED" : "PENDING";
        String to = switch (action) {
            case "SUBMIT" -> "PENDING";
            case "APPROVED" -> "APPROVED";
            default -> "RETURNED";
        };
        SysUser operator = userMapper.selectById(actor);
        ApprovalCommand cmd = ApprovalCommand.builder()
                .orgId(task.getOrgId())
                .bizType("PATROL_PLAN")
                .bizId(task.getTaskId())
                .bizNo("XC-" + task.getTaskId())
                .bizTitle(task.getPointName())
                .fromStatus(from)
                .toStatus(to)
                .operatorId(actor)
                .operatorName(operator == null ? null : operator.getNickName())
                .remark(remark)
                .build();
        switch (action) {
            case "SUBMIT" -> approvalPort.submit(cmd);
            case "APPROVED" -> approvalPort.approve(cmd);
            default -> approvalPort.reject(cmd);
        }
    }

    private DutyPatrolReviewLog appendReview(DutyPatrolTask task, String action, String remark, Long actor) {
        SysUser user = userMapper.selectById(actor);
        DutyPatrolReviewLog entry = new DutyPatrolReviewLog();
        entry.setTaskId(task.getTaskId());
        entry.setOrgId(task.getOrgId());
        entry.setAction(action);
        entry.setActorName(user == null || !StringUtils.hasText(user.getNickName()) ? "账号 " + actor : user.getNickName());
        entry.setRemark(remark);
        entry.setCreateBy(actor);
        entry.setCreateTime(LocalDateTime.now(BUSINESS_ZONE));
        reviewMapper.insert(entry);
        return entry;
    }

    private static boolean approvedForExecution(DutyPatrolTask task) {
        return task.getPlanReviewStatus() == null || "APPROVED".equals(task.getPlanReviewStatus());
    }

    private static String safePlaybackPath(String path) {
        if (!StringUtils.hasText(path)) return null;
        if (path.startsWith("/duty-media/") && !path.contains("..") && !path.contains("\\")) return path;
        try {
            java.net.URI uri = java.net.URI.create(path);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null ? path : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static void captureQuality(DutyPatrolTask task, String value) {
        if (task.getCameraCode() == null) return;
        if (value == null || !VIDEO_QUALITIES.contains(value)) throw new ServiceException("请选择视频画质");
        task.setVideoQuality(value);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyPatrolTaskVO assign(Long taskId, DutyPatrolAssignRequest request) {
        DutyPatrolTask task = getRequiredTask(taskId);
        if (!SecurityUtils.hasAuthority("emg:duty:patrol:assign")) {
            throw new AccessDeniedException("当前账号没有巡查任务分配权限");
        }
        if (!approvedForExecution(task)) {
            throw new ServiceException("未审批通过的巡查任务不可分配");
        }
        if (!"TODO".equals(task.getTaskStatus())) {
            throw new ServiceException("已上报的整改事项请在信息记录中转派");
        }
        SysUser owner = requireOwner(request.getOwnerId(), task.getOrgId());
        task.setOwnerId(owner.getUserId());
        task.setOwnerName(owner.getNickName());
        taskMapper.updateById(task);
        return toVO(task, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyRecordVO report(Long taskId, DutyPatrolReportRequest request) {
        DutyPatrolTask task = getRequiredTask(taskId);
        Long userId = requireExecutable(task);
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        if (request.getDeadline() == null || !request.getDeadline().isAfter(now)) {
            throw new ServiceException("请设置晚于当前时间的整改时限");
        }
        if (!Set.of("ROAD", "EQUIPMENT").contains(request.getIssueType())) throw new ServiceException("请选择有效的问题类别");
        captureQuality(task, request.getVideoQuality());
        if (task.getCameraCode() != null && (request.getVideoIssueType() == null || !VIDEO_ISSUES.contains(request.getVideoIssueType()))) {
            throw new ServiceException("请选择视频异常类型");
        }
        String issue = request.getIssueDesc().trim();
        DutyRecordSourceCommand command = new DutyRecordSourceCommand();
        command.setRecordType(request.getIssueType());
        command.setRecordTitle(task.getPointName() + "：" + abbreviate(issue, 60));
        command.setRecordContent(issue);
        command.setSource("PATROL");
        command.setSourceNo("PATROL-" + now.format(DateTimeFormatter.BASIC_ISO_DATE)
                + "-" + String.format("%03d", task.getTaskId()));
        command.setSourceSummary(task.getCameraCode() == null ? "巡查发现现场异常，已登记"
                : "视频巡查异常 · " + task.getCameraCode());
        command.setSourceRefId(task.getTaskId());
        command.setHappenTime(now);
        command.setLocation(task.getPointName());
        command.setAssigneeId(request.getAssigneeId());
        command.setCorrectionDeadline(request.getDeadline());
        command.setFocusFlag(request.getFocusFlag());
        command.setExtraFields(buildExtraFields(task, request, now));
        DutyRecordVO record = recordService.createFromSource(command);

        task.setTaskStatus("RECTIFYING");
        task.setIssueType(request.getIssueType());
        task.setIssueDesc(issue);
        task.setDeadline(request.getDeadline());
        task.setRecordId(record.getRecordId());
        stampExecution(task, userId, now);
        taskMapper.updateById(task);
        return record;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyPatrolTaskVO complete(Long taskId, DutyPatrolCompleteRequest request) {
        DutyPatrolTask task = getRequiredTask(taskId);
        Long userId = requireExecutable(task);
        List<String> checklist = checklist(task);
        Set<Integer> checked = request.checkedItems() == null ? Set.of() : request.checkedItems();
        if (checked.size() != checklist.size()
                || !java.util.stream.IntStream.range(0, checklist.size()).allMatch(checked::contains)) {
            throw new ServiceException("请逐项确认检查标准；有异常时请选择异常上报");
        }
        String note = request.executionNote() == null ? "" : request.executionNote().strip();
        captureQuality(task, request.videoQuality());
        boolean streamUnavailable = task.getCameraCode() != null && ("OFFLINE".equals(task.getVideoQuality())
                || safePlaybackPath(task.getPlaybackPath()) == null || !cameraAvailableForNormal(task));
        if (streamUnavailable) {
            // 点位离线或无可播放画面时，允许大屏/现场人工核验后按正常办结，避免任务永久卡在待执行
            if (!Boolean.TRUE.equals(request.manualVerified())) {
                throw new ServiceException("点位离线、失效或无可播放画面，请勾选人工核验或走异常上报");
            }
            note = note.startsWith("[大屏/现场人工核验]") ? note
                    : "[大屏/现场人工核验] " + (note.isEmpty() ? "点位无可用视频流，已通过监控大屏/现场人工核验确认正常" : note);
        }
        task.setTaskStatus("NORMAL");
        task.setExecutionNote(note);
        stampExecution(task, userId, LocalDateTime.now(BUSINESS_ZONE));
        taskMapper.updateById(task);
        return toVO(task, null);
    }

    @Override
    public List<DutyPatrolAttachmentVO> attachments(Long taskId) {
        DutyPatrolTask task = readableTask(taskId);
        return attachmentMapper.selectList(new LambdaQueryWrapper<DutyPatrolAttachment>()
                        .eq(DutyPatrolAttachment::getTaskId, task.getTaskId())
                        .eq(DutyPatrolAttachment::getOrgId, task.getOrgId())
                        .orderByAsc(DutyPatrolAttachment::getAttachmentId)).stream()
                .map(this::toAttachmentVO).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long uploadAttachment(Long taskId, MultipartFile file) {
        DutyPatrolTask task = getRequiredTask(taskId);
        Long userId = requireExecutable(task);
        if (file == null || file.isEmpty()) {
            throw new ServiceException("请选择要上传的照片");
        }
        if (file.getSize() > 5 * 1024 * 1024L) {
            throw new ServiceException("单张照片不能超过 5MB");
        }
        long count = attachmentMapper.selectCount(new LambdaQueryWrapper<DutyPatrolAttachment>()
                .eq(DutyPatrolAttachment::getTaskId, taskId));
        if (count >= 6) {
            throw new ServiceException("每个巡查任务最多上传 6 张照片");
        }
        // 图片扩展名与 MIME 双白名单统一在存储层校验，堵死「evil.html + 伪造 image/png」绕过
        FileStorageService.StoredFile stored = fileStorageService.storeImage(file, "duty-patrol");
        String storedName = stored.storedName();
        DutyPatrolAttachment attachment = new DutyPatrolAttachment();
        attachment.setOrgId(task.getOrgId());
        attachment.setTaskId(taskId);
        attachment.setFileName(stored.originalName());
        attachment.setStoredName(storedName);
        attachment.setFileSize(stored.size());
        attachment.setContentType(stored.contentType());
        attachment.setUploadedBy(userId);
        try {
            attachmentMapper.insert(attachment);
        } catch (RuntimeException ex) {
            // 附件表登记失败必须清理已落盘照片，避免孤儿文件堆积
            fileStorageService.delete("duty-patrol/" + storedName);
            throw ex;
        }
        return attachment.getAttachmentId();
    }

    @Override
    public ResponseEntity<Resource> downloadAttachment(Long attachmentId) {
        DutyPatrolAttachment attachment = attachmentMapper.selectById(attachmentId);
        if (attachment == null) {
            throw new ServiceException("照片不存在");
        }
        readableTask(attachment.getTaskId());
        InputStream inputStream = fileStorageService.openStream("duty-patrol/" + attachment.getStoredName());
        // 统一按扩展名映射安全媒体类型，不信任库里存的历史 contentType
        return AttachmentSecurityPolicy.applyDownloadHeaders(ResponseEntity.ok(), attachment.getFileName())
                .body(new InputStreamResource(inputStream));
    }

    private DutyPatrolTask readableTask(Long taskId) {
        DutyPatrolTask task = taskMapper.selectOne(new LambdaQueryWrapper<DutyPatrolTask>()
                .eq(DutyPatrolTask::getTaskId, taskId)
                .in(DutyPatrolTask::getOrgId, readableOrgIds()));
        if (task == null) {
            throw new ServiceException("巡查任务不存在或已被删除");
        }
        return task;
    }

    private DutyPatrolAttachmentVO toAttachmentVO(DutyPatrolAttachment attachment) {
        DutyPatrolAttachmentVO vo = new DutyPatrolAttachmentVO();
        vo.setAttachmentId(attachment.getAttachmentId());
        vo.setTaskId(attachment.getTaskId());
        vo.setFileName(attachment.getFileName());
        vo.setFileSize(attachment.getFileSize());
        vo.setContentType(attachment.getContentType());
        vo.setCreateTime(attachment.getCreateTime());
        if (attachment.getUploadedBy() != null) {
            SysUser user = userMapper.selectById(attachment.getUploadedBy());
            vo.setUploaderName(user == null ? null : user.getNickName());
        }
        return vo;
    }

    private boolean cameraAvailableForNormal(DutyPatrolTask task) {
        DutyPatrolCamera camera = cameraMapper.selectOne(new LambdaQueryWrapper<DutyPatrolCamera>()
                .eq(DutyPatrolCamera::getOrgId, task.getOrgId()).eq(DutyPatrolCamera::getCameraCode, task.getCameraCode()));
        return camera != null && !"OFFLINE".equals(camera.getConnectionStatus());
    }

    private Long requireExecutable(DutyPatrolTask task) {
        if (!approvedForExecution(task)) throw new ServiceException("巡查任务尚未通过审批");
        if (!"TODO".equals(task.getTaskStatus())) {
            throw new ServiceException("该巡查任务已提交结果");
        }
        Long userId = requireUserId();
        if (!canExecute(task, userId)) {
            throw new AccessDeniedException("仅巡查执行人、值班长或管理员可提交结果");
        }
        return userId;
    }

    private boolean canExecute(DutyPatrolTask task, Long userId) {
        if (!SecurityUtils.hasAuthority(PERM_REPORT)) {
            return false;
        }
        // 管理权、本人被指派、未指定执行人（待认领），或已到计划时间/跨班遗留任务均允许当班具备上报权的值班员执行
        if (SecurityUtils.hasAuthority(PERM_MANAGE)
                || task.getOwnerId() == null
                || userId.equals(task.getOwnerId())) {
            return true;
        }
        return task.getPlanTime() != null && !task.getPlanTime().isAfter(LocalDateTime.now(BUSINESS_ZONE));
    }

    private void stampExecution(DutyPatrolTask task, Long userId, LocalDateTime when) {
        SysUser user = userMapper.selectById(userId);
        task.setExecutedBy(userId);
        task.setExecutorName(user == null ? null : user.getNickName());
        task.setExecutedAt(when);
    }

    private List<String> checklist(DutyPatrolTask task) {
        return task.getChecklist() == null ? List.of() : task.getChecklist().lines().toList();
    }

    private Set<Long> readableOrgIds() {
        Long org = requireCurrentOrgId();
        return SecurityUtils.getCurrentIncludeChildren().orElse(false)
                ? orgScopeService.getOrgAndDescendantIds(org) : Set.of(org);
    }

    private Map<String, String> buildExtraFields(DutyPatrolTask task, DutyPatrolReportRequest request,
                                                 LocalDateTime now) {
        Map<String, String> fields = new HashMap<>();
        fields.put("巡查点位", task.getPointName());
        if (task.getCameraCode() != null) {
            fields.put("摄像机编号", task.getCameraCode());
            fields.put("视频来源", "DEMO".equals(task.getVideoSource()) ? "站内样片" : "外部接入");
            fields.put("画质评价", switch (task.getVideoQuality()) {
                case "CLEAR" -> "清晰"; case "BLURRY" -> "模糊"; case "STUTTER" -> "卡顿"; default -> "离线";
            });
            fields.put("视频异常类型", switch (request.getVideoIssueType()) {
                case "TRAFFIC" -> "车流过大"; case "CONGESTION" -> "拥堵"; case "ACCIDENT" -> "事故";
                case "CAMERA" -> "设备或画面故障"; default -> "其他";
            });
        }
        fields.put("巡查内容", nullToEmpty(task.getPatrolItem()));
        if ("ROAD".equals(request.getIssueType())) {
            fields.put("施工路段", task.getPointName());
            fields.put("施工时间", now.format(EXTRA_TIME_FORMAT));
        } else {
            fields.put("设备名称", nullToEmpty(task.getPatrolItem()));
            fields.put("维护时间", now.format(EXTRA_TIME_FORMAT));
        }
        return fields;
    }

    private Map<Long, DutyRecord> loadRecords(List<DutyPatrolTask> tasks) {
        List<Long> recordIds = tasks.stream().map(DutyPatrolTask::getRecordId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (recordIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return recordMapper.selectList(new LambdaQueryWrapper<DutyRecord>()
                        .in(DutyRecord::getOrgId, readableOrgIds())
                        .eq(DutyRecord::getSource, "PATROL")
                        .in(DutyRecord::getRecordId, recordIds)).stream()
                .collect(Collectors.toMap(DutyRecord::getRecordId, Function.identity(), (a, b) -> a));
    }

    private DutyPatrolTaskVO toVO(DutyPatrolTask task, DutyRecord record) {
        DutyPatrolTaskVO vo = new DutyPatrolTaskVO();
        vo.setTaskId(task.getTaskId());
        vo.setOrgId(task.getOrgId());
        vo.setCameraCode(task.getCameraCode());
        vo.setCameraName(task.getCameraName());
        vo.setVideoSource(task.getVideoSource());
        vo.setPlaybackPath(safePlaybackPath(task.getPlaybackPath()));
        vo.setVideoQuality(task.getVideoQuality());
        vo.setCameraOffline(task.getCameraCode() != null && !cameraAvailableForNormal(task));
        vo.setPlanReviewStatus(task.getPlanReviewStatus());
        vo.setPlanReviewName(task.getPlanReviewName());
        vo.setPlanReviewAt(task.getPlanReviewAt());
        vo.setPlanReviewRemark(task.getPlanReviewRemark());
        vo.setPlanName(task.getPlanName());
        vo.setChecklist(checklist(task));
        vo.setExecutionNote(task.getExecutionNote());
        vo.setExecutedAt(task.getExecutedAt());
        vo.setExecutorName(task.getExecutorName());
        vo.setCreateTime(task.getCreateTime());
        vo.setUpdateTime(task.getUpdateTime());
        vo.setPointName(task.getPointName());
        vo.setPointId(task.getPointId());
        vo.setPatrolItem(task.getPatrolItem());
        vo.setPlanTime(task.getPlanTime());
        vo.setShiftId(task.getShiftId());
        vo.setShiftDate(task.getShiftDate());
        vo.setShiftName(task.getShiftName());
        vo.setOwnerId(task.getOwnerId());
        vo.setOwnerName(task.getOwnerName());
        vo.setTaskStatus(task.getTaskStatus());
        vo.setPriority(task.getPriority());
        vo.setIssueType(task.getIssueType());
        vo.setIssueDesc(task.getIssueDesc());
        vo.setRecordId(task.getRecordId());
        vo.setAcceptedAt(task.getAcceptedAt());
        if (record != null && Objects.equals(record.getOrgId(), task.getOrgId())
                && Objects.equals(record.getSourceRefId(), task.getTaskId())) {
            vo.setRecordNo(record.getRecordNo());
            vo.setRecordStatus(record.getRecordStatus());
            vo.setRectificationAssigneeName(record.getAssigneeName());
            vo.setDeadline(record.getCorrectionDeadline());
            if ("COMPLETED".equals(record.getRecordStatus()) || "ARCHIVED".equals(record.getRecordStatus())) {
                vo.setTaskStatus("ACCEPTED");
                vo.setAcceptedAt(record.getCompletedAt());
            } else if ("PENDING_REVIEW".equals(record.getRecordStatus())) {
                vo.setTaskStatus("PENDING_REVIEW");
            } else if ("RETURNED".equals(record.getReviewStatus())) {
                vo.setTaskStatus("RETURNED");
            }
        } else if (task.getRecordId() != null) {
            vo.setTaskStatus("UNAVAILABLE");
        }
        return vo;
    }

    private DutyPatrolTask getRequiredTask(Long taskId) {
        assertLocalView();
        DutyPatrolTask task = taskMapper.selectOne(new LambdaQueryWrapper<DutyPatrolTask>()
                .eq(DutyPatrolTask::getTaskId, taskId)
                .eq(DutyPatrolTask::getOrgId, requireCurrentOrgId())
                .last("FOR UPDATE"));
        if (task == null) {
            throw new ServiceException("巡查任务不存在或已被删除");
        }
        if (!Objects.equals(task.getOrgId(), requireCurrentOrgId())) {
            throw new AccessDeniedException("无权处理其他单位的巡查任务");
        }
        return task;
    }

    private void assertLocalView() {
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false)) {
            throw new AccessDeniedException("含下级监管视图只读，请切换为本级后再操作");
        }
    }

    @Override
    public DutyPatrolStatsVO stats() {
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        YearMonth startMonth = YearMonth.from(now).minusMonths(5);
        // 未审批（PENDING）与被退回（RETURNED）的计划、以及未来计划都不属于已发生的巡查，统计需排除
        List<DutyPatrolTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<DutyPatrolTask>()
                .in(DutyPatrolTask::getOrgId, readableOrgIds())
                .ge(DutyPatrolTask::getPlanTime, startMonth.atDay(1).atStartOfDay())
                .and(w -> w.isNull(DutyPatrolTask::getPlanReviewStatus)
                        .or().notIn(DutyPatrolTask::getPlanReviewStatus, List.of("PENDING", "RETURNED")))
                .le(DutyPatrolTask::getPlanTime, now));
        DutyPatrolStatsVO vo = new DutyPatrolStatsVO();
        long total = tasks.size();
        long todo = 0;
        long normal = 0;
        long rectifying = 0;
        long accepted = 0;
        long pendingReview = 0;
        long overdue = 0;
        long highPriority = 0;
        long issue = 0;
        long rectifyMinutes = 0;
        long rectifyCount = 0;
        Map<Long, DutyRecord> records = loadRecords(tasks);
        Map<String, long[]> monthly = new java.util.LinkedHashMap<>();
        for (int i = 0; i < 6; i++) {
            monthly.put(startMonth.plusMonths(i).toString(), new long[]{0, 0});
        }
        for (DutyPatrolTask task : tasks) {
            // 整改中的任务若关联记录已提交待复核，归入「待复核」而非「整改中」，两者互斥，
            // 保证各状态相加等于 total（此前双计会让合计大于总数）
            boolean rectifyPendingReview = "RECTIFYING".equals(task.getTaskStatus())
                    && task.getRecordId() != null
                    && records.get(task.getRecordId()) != null
                    && "PENDING_REVIEW".equals(records.get(task.getRecordId()).getRecordStatus());
            switch (String.valueOf(task.getTaskStatus())) {
                case "TODO" -> todo++;
                case "NORMAL" -> normal++;
                case "RECTIFYING" -> {
                    if (rectifyPendingReview) {
                        pendingReview++;
                    } else {
                        rectifying++;
                    }
                }
                case "ACCEPTED" -> accepted++;
                case "PENDING_REVIEW" -> pendingReview++;
                default -> {
                    // 其它状态不单独统计
                }
            }
            if ("TODO".equals(task.getTaskStatus()) && task.getPlanTime() != null && task.getPlanTime().isBefore(now)) {
                overdue++;
            }
            if (Set.of("HIGH", "URGENT").contains(String.valueOf(task.getPriority()))) {
                highPriority++;
            }
            if (StringUtils.hasText(task.getIssueType()) || task.getDeadline() != null) {
                issue++;
            }
            if (task.getExecutedAt() != null && task.getAcceptedAt() != null
                    && !task.getAcceptedAt().isBefore(task.getExecutedAt())) {
                rectifyMinutes += java.time.Duration.between(task.getExecutedAt(), task.getAcceptedAt()).toMinutes();
                rectifyCount++;
            }
            if (task.getPlanTime() != null) {
                long[] bucket = monthly.get(YearMonth.from(task.getPlanTime()).toString());
                if (bucket != null) {
                    bucket[0]++;
                    // 正常办结与验收通过都算「已完成」，否则只算 ACCEPTED 会让趋势完成率恒为 0
                    if ("NORMAL".equals(task.getTaskStatus()) || "ACCEPTED".equals(task.getTaskStatus())) {
                        bucket[1]++;
                    }
                }
            }
        }
        vo.setTotal(total);
        vo.setTodo(todo);
        vo.setNormal(normal);
        vo.setRectifying(rectifying);
        vo.setAccepted(accepted);
        vo.setPendingReview(pendingReview);
        vo.setOverdue(overdue);
        vo.setHighPriority(highPriority);
        vo.setCompletionRate(percent(normal + accepted, total));
        vo.setIssueRate(percent(issue, total));
        vo.setAvgRectifyHours(rectifyCount == 0 ? null
                : java.math.BigDecimal.valueOf(rectifyMinutes / 60.0 / rectifyCount)
                .setScale(1, java.math.RoundingMode.HALF_UP));
        monthly.forEach((month, bucket) -> vo.getMonthly().add(
                new DutyPatrolStatsVO.Trend(month, bucket[0], bucket[1])));
        return vo;
    }

    /**
     * 计算百分比，保留一位小数；无样本（分母为 0）时返回 null，避免展示假 0。
     *
     * @param part  分子
     * @param total 分母
     * @return 百分比，无样本时为 null
     */
    private java.math.BigDecimal percent(long part, long total) {
        if (total <= 0) {
            return null;
        }
        return java.math.BigDecimal.valueOf(part * 100.0 / total)
                .setScale(1, java.math.RoundingMode.HALF_UP);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long taskId) {
        DutyPatrolTask task = getRequiredTask(taskId);
        if (!"TODO".equals(task.getTaskStatus()) || task.getRecordId() != null) {
            throw new ServiceException("仅待巡查且未上报异常的任务可删除");
        }
        if (handoverItemMapper != null) {
            long refCount = handoverItemMapper.selectCount(new LambdaQueryWrapper<DutyHandoverItem>()
                    .eq(DutyHandoverItem::getSource, "PATROL")
                    .eq(DutyHandoverItem::getSourceRefId, taskId));
            if (refCount > 0) {
                throw new ServiceException("该巡查任务已被交接班引用，不能删除");
            }
        }
        List<DutyPatrolAttachment> attachments = attachmentMapper.selectList(
                new LambdaQueryWrapper<DutyPatrolAttachment>()
                        .eq(DutyPatrolAttachment::getTaskId, taskId));
        for (DutyPatrolAttachment attachment : attachments) {
            if (fileStorageService != null && StringUtils.hasText(attachment.getStoredName())) {
                try {
                    fileStorageService.delete("duty-patrol/" + attachment.getStoredName());
                } catch (Exception ex) {
                    log.warn("删除巡查附件存储文件失败，忽略继续: taskId={}, storedName={}",
                            taskId, attachment.getStoredName(), ex);
                }
            }
            attachmentMapper.deleteById(attachment.getAttachmentId());
        }
        reviewMapper.delete(new LambdaQueryWrapper<DutyPatrolReviewLog>()
                .eq(DutyPatrolReviewLog::getTaskId, taskId));
        if (approvalEngineService != null) {
            approvalEngineService.cancelByBiz("PATROL_PLAN", taskId, "删除巡查任务");
        }
        taskMapper.deleteById(taskId);
        if (operationLogRecorder != null) {
            operationLogRecorder.record("应急值守", "DELETE", "日常巡查",
                    "删除巡查任务：" + nullToEmpty(task.getPointName()) + "（ID=" + taskId + "）");
        }
    }

    private String patrolRoutePath(DutyPatrolTask task) {
        if (task == null || task.getTaskId() == null) {
            return "/duty/patrols";
        }
        StringBuilder sb = new StringBuilder("/duty/patrols?taskId=").append(task.getTaskId());
        if (task.getPlanTime() != null) {
            sb.append("&date=").append(task.getPlanTime().toLocalDate());
        }
        return sb.toString();
    }

    private void assertManager() {
        Long userId = requireUserId();
        if (!SecurityUtils.hasAuthority(PERM_MANAGE)) {
            throw new AccessDeniedException("当前账号没有巡查任务管理权限");
        }
    }

    private SysUser requireOwner(Long ownerId, Long orgId) {
        SysUser owner = userMapper.selectById(ownerId);
        if (owner == null || !Objects.equals(owner.getOrgId(), orgId)
                || !Integer.valueOf(1).equals(owner.getStatus())) {
            throw new ServiceException("责任人必须是当前单位的有效用户");
        }
        return owner;
    }

    private List<String> currentRoles(Long userId) {
        return userRoleMapper.selectRoleCodesByUserId(userId);
    }

    private Long requireUserId() {
        return SecurityUtils.getCurrentUserId().orElseThrow(() -> new AccessDeniedException("登录已失效"));
    }

    private Long requireCurrentOrgId() {
        return SecurityUtils.getCurrentOrgId().orElseThrow(() -> new AccessDeniedException("当前机构信息缺失"));
    }

    private String abbreviate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength) + "…";
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}

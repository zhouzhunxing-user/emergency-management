package com.jtzn.emergency.duty.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.duty.entity.DutyPatrolReviewLog;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolReviewRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyPatrolCameraVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyPatrolStatsVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyPatrolAttachmentVO;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolAssignRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolCompleteRequest;
import org.springframework.format.annotation.DateTimeFormat;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolCreateRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolQueryRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolReportRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyPatrolTaskVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordVO;
import com.jtzn.emergency.duty.service.DutyPatrolService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

/**
 * 日常巡查接口
 */
@RestController
@RequestMapping("/emgDutyPatrol")
public class DutyPatrolController {

    @Resource
    private DutyPatrolService dutyPatrolService;

    /**
     * 查询当前单位巡查任务
     *
     * @param date       日期
     * @param taskStatus 状态
     * @return 巡查任务列表
     */
    @GetMapping("/list")
    @PreAuthorize("hasAuthority('emg:duty:patrol:list')")
    public ApiResult<List<DutyPatrolTaskVO>> list(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                                  @RequestParam(required = false) String taskStatus,
                                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate shiftDate,
                                                  @RequestParam(required = false) Long shiftId) {
        DutyPatrolQueryRequest param = new DutyPatrolQueryRequest();
        param.setDate(date);
        param.setTaskStatus(taskStatus);
        param.setShiftDate(shiftDate);
        param.setShiftId(shiftId);
        return ApiResult.ok(dutyPatrolService.list(param));
    }

    /**
     * 巡查统计。
     *
     * @return 统计结果
     */
    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('emg:duty:patrol:stats')")
    public ApiResult<DutyPatrolStatsVO> stats() {
        return ApiResult.ok(dutyPatrolService.stats());
    }

    /**
     * 新建巡查任务
     *
     * @param request 新建参数
     * @return 巡查任务
     */
    @PostMapping
    @PreAuthorize("hasAuthority('emg:duty:patrol:create')")
    public ApiResult<DutyPatrolTaskVO> create(@RequestBody @Valid DutyPatrolCreateRequest request) {
        return ApiResult.ok(dutyPatrolService.create(request));
    }

    /**
     * 分配巡查任务
     *
     * @param taskId  任务ID
     * @param request 分配参数
     * @return 巡查任务
     */
    @PostMapping("/{taskId}/assign")
    @PreAuthorize("hasAuthority('emg:duty:patrol:assign')")
    public ApiResult<DutyPatrolTaskVO> assign(@PathVariable Long taskId,
                                              @RequestBody @Valid DutyPatrolAssignRequest request) {
        return ApiResult.ok(dutyPatrolService.assign(taskId, request));
    }

    /**
     * 上报巡查异常并同步生成信息记录
     *
     * @param taskId  巡查任务ID
     * @param request 上报参数
     * @return 台账记录
     */
    @PostMapping("/{taskId}/report")
    @PreAuthorize("hasAuthority('emg:duty:patrol:report')")
    public ApiResult<DutyRecordVO> report(@PathVariable Long taskId,
                                          @RequestBody @Valid DutyPatrolReportRequest request) {
        return ApiResult.ok(dutyPatrolService.report(taskId, request));
    }
    @GetMapping("/cameras")
    @PreAuthorize("hasAuthority('emg:duty:patrol:list')")
    public ApiResult<List<DutyPatrolCameraVO>> cameras() {
        return ApiResult.ok(dutyPatrolService.cameras());
    }

    /**
     * 标准巡查点位列表：本级可写，含下级时只读可见。
     *
     * @return 标准点位列表
     */
    @GetMapping("/points")
    @PreAuthorize("hasAnyAuthority('emg:duty:patrol:list', 'emg:duty:patrol:create', "
            + "'emg:config:duty:patrol:edit')")
    public ApiResult<List<com.jtzn.emergency.duty.entity.DutyPatrolPoint>> points() {
        return ApiResult.ok(dutyPatrolService.points());
    }

    @PostMapping("/points")
    @PreAuthorize("hasAnyAuthority('emg:duty:patrol:create', 'emg:config:duty:patrol:edit')")
    public ApiResult<com.jtzn.emergency.duty.entity.DutyPatrolPoint> createPoint(
            @RequestBody com.jtzn.emergency.duty.entity.DutyPatrolPoint request) {
        return ApiResult.ok(dutyPatrolService.savePoint(null, request));
    }

    @PutMapping("/points/{id}")
    @PreAuthorize("hasAnyAuthority('emg:duty:patrol:create', 'emg:config:duty:patrol:edit')")
    public ApiResult<com.jtzn.emergency.duty.entity.DutyPatrolPoint> updatePoint(
            @PathVariable Long id, @RequestBody com.jtzn.emergency.duty.entity.DutyPatrolPoint request) {
        return ApiResult.ok(dutyPatrolService.savePoint(id, request));
    }

    @DeleteMapping("/points/{id}")
    @PreAuthorize("hasAnyAuthority('emg:duty:patrol:create', 'emg:config:duty:patrol:edit')")
    public ApiResult<Void> deletePoint(@PathVariable Long id) {
        dutyPatrolService.deletePoint(id);
        return ApiResult.ok();
    }

    @PostMapping("/cameras")
    @PreAuthorize("hasAnyAuthority('emg:duty:patrol:create', 'emg:config:duty:patrol:edit')")
    public ApiResult<com.jtzn.emergency.duty.entity.DutyPatrolCamera> createCamera(
            @RequestBody com.jtzn.emergency.duty.entity.DutyPatrolCamera request) {
        return ApiResult.ok(dutyPatrolService.saveCamera(null, request));
    }

    @PutMapping("/cameras/{id}")
    @PreAuthorize("hasAnyAuthority('emg:duty:patrol:create', 'emg:config:duty:patrol:edit')")
    public ApiResult<com.jtzn.emergency.duty.entity.DutyPatrolCamera> updateCamera(
            @PathVariable Long id, @RequestBody com.jtzn.emergency.duty.entity.DutyPatrolCamera request) {
        return ApiResult.ok(dutyPatrolService.saveCamera(id, request));
    }

    @DeleteMapping("/cameras/{id}")
    @PreAuthorize("hasAnyAuthority('emg:duty:patrol:create', 'emg:config:duty:patrol:edit')")
    public ApiResult<Void> deleteCamera(@PathVariable Long id) {
        dutyPatrolService.deleteCamera(id);
        return ApiResult.ok();
    }

    @GetMapping("/{taskId}/reviews")
    @PreAuthorize("hasAuthority('emg:duty:patrol:list')")
    public ApiResult<List<DutyPatrolReviewLog>> reviewHistory(@PathVariable Long taskId) {
        return ApiResult.ok(dutyPatrolService.reviewHistory(taskId));
    }

    @PostMapping("/{taskId}/review")
    @PreAuthorize("#request.action() == 'SUBMIT' ? hasAuthority('emg:duty:patrol:create') : hasAuthority('emg:duty:patrol:review')")
    public ApiResult<DutyPatrolTaskVO> review(@PathVariable Long taskId, @RequestBody @Valid DutyPatrolReviewRequest request) {
        return ApiResult.ok(dutyPatrolService.review(taskId, request));
    }

    @PostMapping("/{taskId}/complete")
    @PreAuthorize("hasAuthority('emg:duty:patrol:report')")
    public ApiResult<DutyPatrolTaskVO> complete(@PathVariable Long taskId,
                                                @RequestBody @Valid DutyPatrolCompleteRequest request) {
        return ApiResult.ok(dutyPatrolService.complete(taskId, request));
    }

    /**
     * 查询巡查任务现场照片
     *
     * @param taskId 巡查任务ID
     * @return 照片列表
     */
    @GetMapping("/{taskId}/attachments")
    @PreAuthorize("hasAuthority('emg:duty:patrol:list')")
    public ApiResult<List<DutyPatrolAttachmentVO>> attachments(@PathVariable Long taskId) {
        return ApiResult.ok(dutyPatrolService.attachments(taskId));
    }

    /**
     * 上传巡查现场照片
     *
     * @param taskId 巡查任务ID
     * @param file   图片文件
     * @return 附件ID
     */
    @PostMapping("/{taskId}/attachment")
    @PreAuthorize("hasAuthority('emg:duty:patrol:report')")
    public ApiResult<Long> uploadAttachment(@PathVariable Long taskId, @RequestParam("file") MultipartFile file) {
        return ApiResult.ok(dutyPatrolService.uploadAttachment(taskId, file));
    }

    /**
     * 下载巡查现场照片
     *
     * @param attachmentId 附件ID
     * @return 文件流
     */
    @GetMapping("/attachment/{attachmentId}/download")
    @PreAuthorize("hasAuthority('emg:duty:patrol:list')")
    public ResponseEntity<org.springframework.core.io.Resource> downloadAttachment(@PathVariable Long attachmentId) {
        return dutyPatrolService.downloadAttachment(attachmentId);
    }

    /**
     * 逻辑删除待巡查任务
     *
     * @param taskId 巡查任务ID
     * @return 空结果
     */
    @DeleteMapping("/{taskId}")
    @PreAuthorize("hasAuthority('emg:duty:patrol:delete')")
    public ApiResult<Void> delete(@PathVariable Long taskId) {
        dutyPatrolService.delete(taskId);
        return ApiResult.ok();
    }
}

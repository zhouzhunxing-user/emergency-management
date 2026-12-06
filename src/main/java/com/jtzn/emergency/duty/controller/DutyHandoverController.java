package com.jtzn.emergency.duty.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverAssignRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverConfirmRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverDecisionRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverDraftRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverItemAddRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverQueryRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverSubmitRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverAttachmentVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverStatsVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverTrackVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyPendingShiftVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyShiftContextVO;
import com.jtzn.emergency.duty.service.DutyHandoverService;
import com.jtzn.emergency.system.pojo.response.UserOption;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 交接班接口。
 */
@RestController
@RequestMapping("/emgDutyHandover")
public class DutyHandoverController {

    @Resource
    private DutyHandoverService handoverService;

    @PostMapping("/page")
    @PreAuthorize("hasAuthority('emg:duty:handover:list')")
    public ApiResult<IPage<DutyHandoverVO>> page(@RequestBody DutyHandoverQueryRequest request) {
        return ApiResult.ok(handoverService.page(request));
    }

    /**
     * 已签字交接单的事项跟踪。
     *
     * @param status  open/closed，空为全部
     * @param keyword 事项编号或标题
     * @param page    页码
     * @param size    每页大小
     * @return 分页结果
     */
    @GetMapping("/tracking")
    @PreAuthorize("hasAuthority('emg:duty:handover:list')")
    public ApiResult<IPage<DutyHandoverTrackVO>> tracking(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResult.ok(handoverService.tracking(status, keyword, page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('emg:duty:handover:list')")
    public ApiResult<DutyHandoverVO> detail(@PathVariable Long id) {
        return ApiResult.ok(handoverService.detail(id));
    }

    @PostMapping("/draft")
    @PreAuthorize("hasAuthority('emg:duty:handover:create')")
    public ApiResult<DutyHandoverVO> createDraft(@RequestBody(required = false) DutyHandoverDraftRequest request) {
        return ApiResult.ok(handoverService.createDraft(request));
    }

    /**
     * 当前值班长已结束但还没有交班的班次列表。
     */
    @GetMapping("/pending-shifts")
    @PreAuthorize("hasAuthority('emg:duty:handover:list')")
    public ApiResult<List<DutyPendingShiftVO>> pendingShifts() {
        return ApiResult.ok(handoverService.pendingShifts());
    }

    /**
     * 接班指派候选人：优先取接班班组，未指定交接单时回退本班组组员。
     *
     * @param handoverId 交接单ID，可为空兼容旧调用
     * @return 候选人
     */
    @GetMapping("/assignee-options")
    @PreAuthorize("hasAuthority('emg:duty:handover:assign')")
    public ApiResult<List<UserOption>> assigneeOptions(@RequestParam(required = false) Long handoverId) {
        return ApiResult.ok(handoverService.assigneeOptions(handoverId));
    }

    /**
     * 交接班统计。
     *
     * @return 统计结果
     */
    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('emg:duty:handover:stats')")
    public ApiResult<DutyHandoverStatsVO> stats() {
        return ApiResult.ok(handoverService.stats());
    }

    /**
     * 提交交接反馈。
     *
     * @param id      交接单ID
     * @param request 反馈内容
     * @return 详情
     */
    @PostMapping("/{id}/feedback")
    @PreAuthorize("hasAuthority('emg:duty:handover:feedback')")
    public ApiResult<DutyHandoverVO> feedback(@PathVariable Long id,
                                              @RequestBody @Valid FeedbackRequest request) {
        return ApiResult.ok(handoverService.feedback(id, request.remark()));
    }

    /**
     * 当前时刻的当班与下一班值班长，用于发起交接前展示。
     */
    @GetMapping("/shift-context")
    @PreAuthorize("hasAuthority('emg:duty:handover:list')")
    public ApiResult<DutyShiftContextVO> shiftContext() {
        return ApiResult.ok(handoverService.shiftContext());
    }

    @PostMapping("/{id}/items")
    @PreAuthorize("hasAuthority('emg:duty:handover:create')")
    public ApiResult<DutyHandoverVO> addItem(@PathVariable Long id,
                                             @RequestBody @Valid DutyHandoverItemAddRequest request) {
        return ApiResult.ok(handoverService.addItem(id, request));
    }

    @PostMapping("/{id}/resync")
    @PreAuthorize("hasAuthority('emg:duty:handover:create')")
    public ApiResult<DutyHandoverVO> resync(@PathVariable Long id) {
        return ApiResult.ok(handoverService.resync(id));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAuthority('emg:duty:handover:create')")
    public ApiResult<DutyHandoverVO> submit(@PathVariable Long id,
                                            @RequestBody @Valid DutyHandoverSubmitRequest request) {
        return ApiResult.ok(handoverService.submit(id, request));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('emg:duty:handover:review')")
    public ApiResult<DutyHandoverVO> approve(@PathVariable Long id,
                                            @RequestBody @Valid DutyHandoverDecisionRequest request) {
        return ApiResult.ok(handoverService.approve(id, request.getOpinion()));
    }

    @PostMapping("/{id}/return")
    @PreAuthorize("hasAnyAuthority('emg:duty:handover:review', 'emg:duty:handover:sign')")
    public ApiResult<DutyHandoverVO> returnForCorrection(@PathVariable Long id,
                                                        @RequestBody @Valid DutyHandoverDecisionRequest request) {
        return ApiResult.ok(handoverService.returnForCorrection(id, request.getOpinion()));
    }

    @PostMapping("/{id}/withdraw")
    @PreAuthorize("hasAuthority('emg:duty:handover:create')")
    public ApiResult<DutyHandoverVO> withdraw(@PathVariable Long id) {
        return ApiResult.ok(handoverService.withdraw(id));
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAuthority('emg:duty:handover:sign')")
    public ApiResult<DutyHandoverVO> confirm(@PathVariable Long id,
                                             @RequestBody @Valid DutyHandoverConfirmRequest request) {
        return ApiResult.ok(handoverService.confirm(id, request));
    }

    @PostMapping("/{id}/items/{itemId}/close")
    @PreAuthorize("hasAnyAuthority('emg:duty:handover:create', 'emg:duty:handover:review')")
    public ApiResult<Void> closeItem(@PathVariable Long id, @PathVariable Long itemId) {
        handoverService.closeItem(id, itemId);
        return ApiResult.ok(null);
    }

    @PostMapping("/{id}/items/{itemId}/assign")
    @PreAuthorize("hasAuthority('emg:duty:handover:assign')")
    public ApiResult<DutyHandoverVO> assignItem(@PathVariable Long id,
                                                @PathVariable Long itemId,
                                                @RequestBody @Valid DutyHandoverAssignRequest request) {
        return ApiResult.ok(handoverService.assignItem(id, itemId, request));
    }

    @PostMapping("/{id}/attachment")
    @PreAuthorize("hasAuthority('emg:duty:handover:create')")
    public ApiResult<DutyHandoverAttachmentVO> uploadAttachment(@PathVariable Long id,
                                                                @RequestParam("file") MultipartFile file) {
        return ApiResult.ok(handoverService.uploadAttachment(id, file));
    }

    /**
     * 交接反馈请求。
     *
     * @param remark 反馈内容
     */
    public record FeedbackRequest(@NotBlank(message = "请填写反馈内容") @Size(max = 1000) String remark) {
    }

    @GetMapping("/attachment/{attachmentId}/download")
    @PreAuthorize("hasAuthority('emg:duty:handover:list')")
    public ResponseEntity<org.springframework.core.io.Resource> downloadAttachment(@PathVariable Long attachmentId) {
        return handoverService.downloadAttachment(attachmentId);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('emg:duty:handover:delete')")
    public ApiResult<Void> deleteDraft(@PathVariable Long id) {
        handoverService.deleteDraft(id);
        return ApiResult.ok();
    }

    @GetMapping("/leader-candidates")
    @PreAuthorize("hasAuthority('emg:duty:handover:list')")
    public ApiResult<List<UserOption>> leaderCandidates(@RequestParam(required = false) Long handoverId) {
        return ApiResult.ok(handoverService.leaderCandidates(handoverId));
    }
}

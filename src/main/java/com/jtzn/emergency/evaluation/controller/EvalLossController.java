package com.jtzn.emergency.evaluation.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.evaluation.entity.EvalCostItem;
import com.jtzn.emergency.evaluation.entity.EvalLossItem;
import com.jtzn.emergency.evaluation.entity.EvalLossStandard;
import com.jtzn.emergency.evaluation.entity.EvalReward;
import com.jtzn.emergency.evaluation.entity.EvalRewardLog;
import com.jtzn.emergency.evaluation.service.EvalLossService;
import jakarta.annotation.Resource;
import com.jtzn.emergency.evaluation.support.EvalPermissions;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 灾害损失评估：处置成本、灾害损失、核定参考标准与奖励责任。
 */
@RestController
@RequestMapping("/emgEvalLoss")
public class EvalLossController {

    @Resource
    private EvalLossService lossService;

    @GetMapping("/{taskId}")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public ApiResult<Map<String, Object>> detail(@PathVariable Long taskId) {
        return ApiResult.ok(lossService.detail(taskId));
    }

    @PostMapping("/{taskId}/cost/prefill")
    @PreAuthorize("hasAuthority('eval:cost:edit')")
    public ApiResult<List<EvalCostItem>> prefillCost(@PathVariable Long taskId) {
        return ApiResult.ok(lossService.prefillCost(taskId));
    }

    @PutMapping("/{taskId}/cost")
    @PreAuthorize("hasAuthority('eval:cost:edit')")
    public ApiResult<List<EvalCostItem>> saveCost(@PathVariable Long taskId,
                                                  @RequestBody EvalLossService.CostRequest request) {
        return ApiResult.ok(lossService.saveCost(taskId, request));
    }

    @PostMapping("/{taskId}/cost/confirm")
    @PreAuthorize("hasAuthority('eval:cost:confirm')")
    public ApiResult<Void> confirmCost(@PathVariable Long taskId) {
        lossService.confirmCost(taskId);
        return ApiResult.ok();
    }

    @PostMapping("/{taskId}/cost/revoke")
    @PreAuthorize("hasAuthority('eval:cost:confirm')")
    public ApiResult<Void> revokeCost(@PathVariable Long taskId,
                                      @RequestBody(required = false) EvalLossService.ActionRequest request) {
        lossService.revokeCost(taskId, request == null ? null : request.note());
        return ApiResult.ok();
    }

    @PutMapping("/{taskId}/loss")
    @PreAuthorize("hasAuthority('eval:loss:edit')")
    public ApiResult<List<EvalLossItem>> saveLoss(@PathVariable Long taskId,
                                                  @RequestBody EvalLossService.LossRequest request) {
        return ApiResult.ok(lossService.saveLoss(taskId, request));
    }

    @PostMapping("/{taskId}/loss/confirm")
    @PreAuthorize("hasAuthority('eval:loss:confirm')")
    public ApiResult<Void> confirmLoss(@PathVariable Long taskId) {
        lossService.confirmLoss(taskId);
        return ApiResult.ok();
    }

    @PostMapping("/{taskId}/loss/revoke")
    @PreAuthorize("hasAuthority('eval:loss:confirm')")
    public ApiResult<Void> revokeLoss(@PathVariable Long taskId,
                                      @RequestBody(required = false) EvalLossService.ActionRequest request) {
        lossService.revokeLoss(taskId, request == null ? null : request.note());
        return ApiResult.ok();
    }

    @GetMapping("/standards")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public ApiResult<List<EvalLossStandard>> standards(@RequestParam(required = false) String category,
                                                       @RequestParam(required = false) String keyword) {
        return ApiResult.ok(lossService.standards(category, keyword));
    }

    @PutMapping("/standards")
    @PreAuthorize("hasAuthority('eval:setting:edit')")
    public ApiResult<Long> saveStandard(@RequestBody EvalLossStandard request) {
        return ApiResult.ok(lossService.saveStandard(request));
    }

    /**
     * 同事件处置效果摘要：供「奖励与责任」页顶部展示，作为奖惩建议依据。
     *
     * @param taskId 灾害损失评估任务ID
     * @return 摘要
     */
    @GetMapping("/{taskId}/effect-summary")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public ApiResult<Map<String, Object>> effectSummary(@PathVariable Long taskId) {
        return ApiResult.ok(lossService.effectSummary(taskId));
    }

    /**
     * 依据处置效果评估自动生成奖惩建议草案（不落库，人工确认调整后再入库）。
     *
     * @param taskId 灾害损失评估任务ID
     * @return 建议草案
     */
    @PostMapping("/{taskId}/rewards/suggest")
    @PreAuthorize("hasAuthority('eval:reward:edit')")
    public ApiResult<List<Map<String, Object>>> suggestRewards(@PathVariable Long taskId) {
        return ApiResult.ok(lossService.suggestRewards(taskId));
    }

    @GetMapping("/{taskId}/rewards")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public ApiResult<List<EvalReward>> rewards(@PathVariable Long taskId) {
        return ApiResult.ok(lossService.rewardList(taskId));
    }

    @PostMapping("/{taskId}/rewards")
    @PreAuthorize("hasAuthority('eval:reward:edit')")
    public ApiResult<Long> createReward(@PathVariable Long taskId,
                                        @RequestBody EvalLossService.RewardRequest request) {
        return ApiResult.ok(lossService.createReward(taskId, request));
    }

    @PutMapping("/rewards/{id}")
    @PreAuthorize("hasAuthority('eval:reward:edit')")
    public ApiResult<Void> updateReward(@PathVariable Long id,
                                        @RequestBody EvalLossService.RewardRequest request) {
        lossService.updateReward(id, request);
        return ApiResult.ok();
    }

    @DeleteMapping("/rewards/{id}")
    @PreAuthorize("hasAuthority('eval:reward:edit')")
    public ApiResult<Void> deleteReward(@PathVariable Long id) {
        lossService.deleteReward(id);
        return ApiResult.ok();
    }

    @PostMapping("/rewards/{id}/confirm")
    @PreAuthorize("hasAuthority('eval:reward:confirm')")
    public ApiResult<Void> confirmReward(@PathVariable Long id,
                                         @RequestBody(required = false) EvalLossService.ActionRequest request) {
        lossService.confirmReward(id, request == null ? null : request.note());
        return ApiResult.ok();
    }

    @PostMapping("/rewards/{id}/adjust")
    @PreAuthorize("hasAuthority('eval:reward:confirm')")
    public ApiResult<Void> adjustReward(@PathVariable Long id,
                                        @RequestBody EvalLossService.RewardAdjustRequest request) {
        lossService.adjustReward(id, request);
        return ApiResult.ok();
    }

    @PostMapping("/rewards/{id}/revoke")
    @PreAuthorize("hasAuthority('eval:reward:confirm')")
    public ApiResult<Void> revokeReward(@PathVariable Long id,
                                        @RequestBody(required = false) EvalLossService.ActionRequest request) {
        lossService.revokeReward(id, request == null ? null : request.note());
        return ApiResult.ok();
    }

    /** 成本/损失核定操作日志（含保存、核定、撤销与说明）。 */
    @GetMapping("/{taskId}/logs")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public ApiResult<List<com.jtzn.emergency.evaluation.entity.EvalLossLog>> lossLogs(
            @PathVariable Long taskId,
            @RequestParam(required = false) String bizType) {
        return ApiResult.ok(lossService.lossLogs(taskId, bizType));
    }

    @GetMapping("/rewards/{id}/logs")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public ApiResult<List<EvalRewardLog>> rewardLogs(@PathVariable Long id) {
        return ApiResult.ok(lossService.rewardLogs(id));
    }

    /** 全局奖惩评估档案查询 */
    @GetMapping("/rewards/archive")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public ApiResult<List<Map<String, Object>>> rewardArchive(
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        return ApiResult.ok(lossService.rewardArchive(kind, targetType, status, keyword));
    }

    /** 全局奖惩评估档案导出 CSV */
    @GetMapping("/rewards/archive/export")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public org.springframework.http.ResponseEntity<byte[]> exportRewardArchive(
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        byte[] bytes = lossService.exportRewardArchiveCsv(kind, targetType, status, keyword);
        return org.springframework.http.ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"reward-archive.csv\"")
                .contentType(org.springframework.http.MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(bytes);
    }
}

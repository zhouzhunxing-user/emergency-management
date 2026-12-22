package com.jtzn.emergency.resource.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.resource.entity.ResourceCategory;
import com.jtzn.emergency.resource.entity.ResourceMaterial;
import com.jtzn.emergency.resource.entity.ResourceStockCheck;
import com.jtzn.emergency.resource.entity.ResourceStockMove;
import com.jtzn.emergency.resource.entity.ResourceTransfer;
import com.jtzn.emergency.resource.entity.ResourceWarehouse;
import com.jtzn.emergency.resource.service.ResourceEventStockService;
import com.jtzn.emergency.resource.service.ResourceMaterialService;
import jakarta.annotation.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 应急物资：分类、仓库、台账、出入库、调拨、盘点。
 */
@RestController
@RequestMapping("/emgResourceMaterial")
public class ResourceMaterialController {

    @Resource
    private ResourceMaterialService materialService;

    @Resource
    private ResourceEventStockService eventStockService;

    public record AuditRequest(boolean approved, String remark) {
    }

    public record ExceptionRequest(String note) {
    }

    public record ReasonRequest(String reason) {
    }

    public record SignRequest(Long receiveWarehouseId, String receiveLocation) {
    }

    // ------------------------------------------------------------------ 分类与仓库

    @GetMapping("/categories")
    @PreAuthorize("hasAnyAuthority('resource:material:list', 'resource:category:edit', 'resource:setting:edit', "
            + "'resource:share:view', 'resource:share:export', 'resource:share:rule')")
    public ApiResult<List<ResourceCategory>> categories(
            @RequestParam(required = false) Boolean includeDisabled) {
        return ApiResult.ok(materialService.listCategories(Boolean.TRUE.equals(includeDisabled)));
    }

    @PostMapping("/categories")
    @PreAuthorize("hasAuthority('resource:category:edit')")
    public ApiResult<Long> addCategory(@RequestBody ResourceCategory request) {
        return ApiResult.ok(materialService.saveCategory(request));
    }

    @PutMapping("/categories")
    @PreAuthorize("hasAuthority('resource:category:edit')")
    public ApiResult<Long> editCategory(@RequestBody ResourceCategory request) {
        return ApiResult.ok(materialService.saveCategory(request));
    }

    @DeleteMapping("/categories/{id}")
    @PreAuthorize("hasAuthority('resource:category:edit')")
    public ApiResult<Void> deleteCategory(@PathVariable Long id) {
        materialService.deleteCategory(id);
        return ApiResult.ok();
    }

    @GetMapping("/warehouses")
    @PreAuthorize("hasAnyAuthority('resource:material:list', 'resource:warehouse:edit', 'resource:setting:edit', "
            + "'resource:ledger:view', 'resource:overview:view', "
            + "'emg:duty:patrol:list', 'emg:duty:patrol:create', 'emg:config:duty:patrol:edit')")
    public ApiResult<List<ResourceWarehouse>> warehouses() {
        return ApiResult.ok(materialService.listWarehouses());
    }

    @PostMapping("/warehouses")
    @PreAuthorize("hasAuthority('resource:warehouse:edit')")
    public ApiResult<Long> addWarehouse(@RequestBody ResourceWarehouse request) {
        return ApiResult.ok(materialService.saveWarehouse(request));
    }

    @PutMapping("/warehouses")
    @PreAuthorize("hasAuthority('resource:warehouse:edit')")
    public ApiResult<Long> editWarehouse(@RequestBody ResourceWarehouse request) {
        return ApiResult.ok(materialService.saveWarehouse(request));
    }

    @DeleteMapping("/warehouses/{id}")
    @PreAuthorize("hasAuthority('resource:warehouse:edit')")
    public ApiResult<Void> deleteWarehouse(@PathVariable Long id) {
        materialService.deleteWarehouse(id);
        return ApiResult.ok();
    }

    // ------------------------------------------------------------------ 物资台账

    @GetMapping("/materials")
    @PreAuthorize("hasAnyAuthority('resource:material:list', 'resource:share:view', 'resource:share:export')")
    public ApiResult<List<Map<String, Object>>> materials(@RequestParam(required = false) String keyword,
                                                          @RequestParam(required = false) Long categoryId,
                                                          @RequestParam(required = false) Long warehouseId,
                                                          @RequestParam(required = false) Boolean warnOnly,
                                                          @RequestParam(required = false) String expireState) {
        return ApiResult.ok(materialService.listMaterials(keyword, categoryId, warehouseId, warnOnly, expireState));
    }

    @PostMapping("/materials")
    @PreAuthorize("hasAuthority('resource:material:create')")
    public ApiResult<Long> addMaterial(@RequestBody ResourceMaterial request) {
        return ApiResult.ok(materialService.saveMaterial(request));
    }

    @PutMapping("/materials")
    @PreAuthorize("hasAuthority('resource:material:edit')")
    public ApiResult<Long> editMaterial(@RequestBody ResourceMaterial request) {
        return ApiResult.ok(materialService.saveMaterial(request));
    }

    @DeleteMapping("/materials/{id}")
    @PreAuthorize("hasAuthority('resource:material:delete')")
    public ApiResult<Void> deleteMaterial(@PathVariable Long id) {
        materialService.deleteMaterial(id);
        return ApiResult.ok();
    }

    @GetMapping("/materials/export")
    @PreAuthorize("hasAuthority('resource:material:export')")
    public ResponseEntity<byte[]> exportMaterials() {
        String content = materialService.exportMaterialsCsv();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"resource-materials.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/materials/template")
    @PreAuthorize("hasAuthority('resource:material:import')")
    public ResponseEntity<byte[]> materialTemplate() {
        String content = materialService.materialTemplateCsv();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"resource-material-template.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content.getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/materials/import")
    @PreAuthorize("hasAuthority('resource:material:import')")
    public ApiResult<Integer> importMaterials(@RequestParam("file") MultipartFile file) {
        return ApiResult.ok(materialService.importMaterials(file));
    }

    /**
     * 可关联的事件：本机构（及可选调入机构）未作废事件与近 90 天已闭环事件。
     *
     * @param targetOrgId 调入机构ID，可空
     * @return 事件选项
     */
    @GetMapping("/events")
    @PreAuthorize("hasAuthority('resource:material:list')")
    public ApiResult<List<Map<String, Object>>> events(@RequestParam(required = false) Long targetOrgId) {
        return ApiResult.ok(materialService.listOpenEvents(targetOrgId));
    }

    // ------------------------------------------------------------------ 出入库

    @GetMapping("/moves")
    @PreAuthorize("hasAuthority('resource:material:list')")
    public ApiResult<List<Map<String, Object>>> moves(@RequestParam(required = false) String moveType,
                                                      @RequestParam(required = false) String status,
                                                      @RequestParam(required = false) String keyword) {
        return ApiResult.ok(materialService.listMoves(moveType, status, keyword));
    }

    @PostMapping("/moves")
    @PreAuthorize("hasAnyAuthority('resource:stock:in', 'resource:stock:out')")
    public ApiResult<Long> addMove(@RequestBody ResourceStockMove request) {
        return ApiResult.ok(materialService.createMove(request));
    }

    /**
     * 按处置方案的物资需求生成出库申请，自动关联事件。
     *
     * @param eventId 事件ID
     * @return 生成结果
     */
    @PostMapping("/moves/from-event/{eventId}")
    @PreAuthorize("hasAnyAuthority('resource:stock:out', 'plan:event:push', 'plan:event:generate')")
    public ApiResult<Map<String, Object>> createMovesFromEvent(@PathVariable Long eventId) {
        return ApiResult.ok(eventStockService.createFromEvent(eventId));
    }

    @PostMapping("/moves/{id}/audit")
    @PreAuthorize("hasAuthority('resource:stock:approve')")
    public ApiResult<Void> auditMove(@PathVariable Long id, @RequestBody AuditRequest request) {
        materialService.approveMove(id, request.approved(), request.remark());
        return ApiResult.ok();
    }

    @PostMapping("/moves/{id}/cancel")
    @PreAuthorize("hasAnyAuthority('resource:stock:in', 'resource:stock:out', 'resource:stock:approve')")
    public ApiResult<Void> cancelMove(@PathVariable Long id,
                                      @RequestBody(required = false) Map<String, String> body) {
        materialService.cancelMove(id, body == null ? null : body.get("reason"));
        return ApiResult.ok();
    }

    @DeleteMapping("/moves/{id}")
    @PreAuthorize("hasAnyAuthority('resource:stock:in', 'resource:stock:out', 'resource:stock:approve')")
    public ApiResult<Void> deleteMove(@PathVariable Long id) {
        materialService.deleteMove(id);
        return ApiResult.ok();
    }

    // ------------------------------------------------------------------ 调拨

    @GetMapping("/transfers/supplyOptions")
    @PreAuthorize("hasAuthority('resource:transfer:create')")
    public ApiResult<List<Map<String, Object>>> supplyOptions(@RequestParam(required = false) String keyword,
                                                              @RequestParam(required = false) Long fromOrgId) {
        return ApiResult.ok(materialService.listSupplyOptions(keyword, fromOrgId));
    }

    @GetMapping("/transfers/targets")
    @PreAuthorize("hasAuthority('resource:material:list')")
    public ApiResult<List<Map<String, Object>>> transferTargets() {
        return ApiResult.ok(materialService.listTransferTargets());
    }

    @GetMapping("/transfers")
    @PreAuthorize("hasAuthority('resource:material:list')")
    public ApiResult<List<Map<String, Object>>> transfers(@RequestParam(required = false) String status,
                                                          @RequestParam(required = false) String keyword,
                                                          @RequestParam(required = false) String scope) {
        return ApiResult.ok(materialService.listTransfers(status, keyword, scope));
    }

    /**
     * 调入去向可选仓库：仅返回目标机构启用仓库的脱敏基础字段。
     *
     * @param orgId 目标机构ID，可空表示当前机构
     * @return 仓库选项
     */
    @GetMapping("/transfers/warehouses")
    @PreAuthorize("hasAuthority('resource:transfer:create')")
    public ApiResult<List<Map<String, Object>>> transferWarehouses(
            @RequestParam(required = false) Long orgId) {
        return ApiResult.ok(materialService.listTransferTargetWarehouses(orgId));
    }

    @PostMapping("/transfers")
    @PreAuthorize("hasAuthority('resource:transfer:create')")
    public ApiResult<Long> addTransfer(@RequestBody ResourceTransfer request) {
        return ApiResult.ok(materialService.createTransfer(request));
    }

    @PostMapping("/transfers/{id}/approve")
    @PreAuthorize("hasAuthority('resource:transfer:approve')")
    public ApiResult<Void> approveTransfer(@PathVariable Long id, @RequestBody AuditRequest request) {
        materialService.approveTransfer(id, request.approved(), request.remark());
        return ApiResult.ok();
    }

    @PostMapping("/transfers/{id}/outbound")
    @PreAuthorize("hasAuthority('resource:transfer:outbound')")
    public ApiResult<Void> outboundTransfer(@PathVariable Long id) {
        materialService.outboundTransfer(id);
        return ApiResult.ok();
    }

    @PostMapping("/transfers/{id}/cancel")
    @PreAuthorize("hasAnyAuthority('resource:transfer:create', 'resource:transfer:approve', 'resource:transfer:outbound')")
    public ApiResult<Void> cancelTransfer(@PathVariable Long id,
                                          @RequestBody(required = false) ReasonRequest request) {
        materialService.cancelTransfer(id, request == null ? null : request.reason());
        return ApiResult.ok();
    }

    @PostMapping("/transfers/{id}/reject-outbound")
    @PreAuthorize("hasAnyAuthority('resource:transfer:sign', 'resource:transfer:outbound')")
    public ApiResult<Void> rejectTransferOutbound(@PathVariable Long id,
                                                  @RequestBody ReasonRequest request) {
        materialService.rejectTransferOutbound(id, request == null ? null : request.reason());
        return ApiResult.ok();
    }

    @PostMapping("/transfers/{id}/sign")
    @PreAuthorize("hasAuthority('resource:transfer:sign')")
    public ApiResult<Void> signTransfer(@PathVariable Long id,
                                        @RequestBody(required = false) SignRequest request) {
        materialService.signTransfer(id,
                request == null ? null : request.receiveWarehouseId(),
                request == null ? null : request.receiveLocation());
        return ApiResult.ok();
    }

    @PostMapping("/transfers/{id}/return")
    @PreAuthorize("hasAuthority('resource:transfer:return')")
    public ApiResult<Void> returnTransfer(@PathVariable Long id) {
        materialService.returnTransfer(id);
        return ApiResult.ok();
    }

    @GetMapping("/transfers/{id}/logs")
    @PreAuthorize("hasAuthority('resource:material:list')")
    public ApiResult<List<com.jtzn.emergency.resource.entity.ResourceTransferLog>> transferLogs(
            @PathVariable Long id) {
        return ApiResult.ok(materialService.listTransferLogs(id));
    }

    @PostMapping("/transfers/{id}/exception")
    @PreAuthorize("hasAuthority('resource:transfer:exception')")
    public ApiResult<Void> markTransferException(@PathVariable Long id,
                                                 @RequestBody ExceptionRequest request) {
        materialService.markTransferException(id, request.note());
        return ApiResult.ok();
    }

    @GetMapping("/transfers/export")
    @PreAuthorize("hasAuthority('resource:material:export')")
    public ResponseEntity<byte[]> exportTransferPlan() {
        String content = materialService.exportTransferPlanCsv();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"resource-transfer-plan.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content.getBytes(StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------------ 盘点

    @GetMapping("/checks")
    @PreAuthorize("hasAuthority('resource:material:list')")
    public ApiResult<List<Map<String, Object>>> checks(@RequestParam(required = false) String status) {
        return ApiResult.ok(materialService.listChecks(status));
    }

    @GetMapping("/checks/{id}")
    @PreAuthorize("hasAuthority('resource:material:list')")
    public ApiResult<Map<String, Object>> checkDetail(@PathVariable Long id) {
        return ApiResult.ok(materialService.checkDetail(id));
    }

    @PostMapping("/checks")
    @PreAuthorize("hasAuthority('resource:check:create')")
    public ApiResult<Long> addCheck(@RequestBody ResourceMaterialService.CheckCreateRequest request) {
        return ApiResult.ok(materialService.createCheck(request));
    }

    @PutMapping("/checks/{id}")
    @PreAuthorize("hasAuthority('resource:check:create')")
    public ApiResult<Void> submitCheck(@PathVariable Long id,
                                       @RequestBody ResourceMaterialService.CheckCreateRequest request) {
        materialService.submitDraftCheck(id, request);
        return ApiResult.ok();
    }

    @PostMapping("/checks/{id}/audit")
    @PreAuthorize("hasAuthority('resource:check:approve')")
    public ApiResult<Void> auditCheck(@PathVariable Long id, @RequestBody AuditRequest request) {
        materialService.approveCheck(id, request.approved(), request.remark());
        return ApiResult.ok();
    }

    @DeleteMapping("/checks/{id}")
    @PreAuthorize("hasAnyAuthority('resource:check:create', 'resource:check:approve')")
    public ApiResult<Void> deleteCheck(@PathVariable Long id) {
        materialService.deleteCheck(id);
        return ApiResult.ok();
    }

    @GetMapping("/checks/{id}/report")
    @PreAuthorize("hasAuthority('resource:material:list')")
    public ApiResult<Map<String, Object>> checkReport(@PathVariable Long id) {
        return ApiResult.ok(materialService.checkReport(id));
    }

    @GetMapping("/checks/{id}/export")
    @PreAuthorize("hasAuthority('resource:material:export')")
    public ResponseEntity<byte[]> exportCheck(@PathVariable Long id) {
        String content = materialService.exportCheckCsv(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"stock-check-diff.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content.getBytes(StandardCharsets.UTF_8));
    }
}

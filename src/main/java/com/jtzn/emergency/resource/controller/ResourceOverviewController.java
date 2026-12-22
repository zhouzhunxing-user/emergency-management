package com.jtzn.emergency.resource.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.resource.service.ResourceLedgerService;
import com.jtzn.emergency.resource.service.ResourceMaterialService;
import com.jtzn.emergency.resource.service.ResourceOverviewService;
import jakarta.annotation.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 应急资源总览。
 */
@RestController
@RequestMapping("/emgResourceOverview")
public class ResourceOverviewController {

    @Resource
    private ResourceLedgerService ledgerService;

    @Resource
    private ResourceMaterialService materialService;

    @Resource
    private ResourceOverviewService overviewService;

    /**
     * 资源总览指标、待办、分类统计与仓库状态。
     *
     * @return 汇总数据
     */
    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('resource:overview:view')")
    public ApiResult<Map<String, Object>> summary() {
        Map<String, Object> ledger = ledgerService.overview();
        Map<String, Object> material = materialService.overview();
        Map<String, Object> kpi = new LinkedHashMap<>();
        kpi.putAll(cast(ledger.get("kpi")));
        kpi.putAll(cast(material.get("kpi")));
        Map<String, Object> todo = new LinkedHashMap<>();
        todo.putAll(cast(ledger.get("todo")));
        todo.putAll(cast(material.get("todo")));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kpi", kpi);
        result.put("todo", todo);
        result.put("certWarnDays", ledger.get("certWarnDays"));
        result.put("categories", material.get("categories"));
        result.put("warehouses", material.get("warehouses"));
        return ApiResult.ok(result);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> cast(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    /**
     * 资源总览地图聚合：仓库锚点、每仓资源明细、图层合计与未上图统计。
     *
     * @return 聚合数据
     */
    @GetMapping("/distribution")
    @PreAuthorize("hasAuthority('resource:overview:view')")
    public ApiResult<Map<String, Object>> distribution() {
        return ApiResult.ok(overviewService.distribution());
    }

    /**
     * 导出当前范围的资源清单。
     *
     * @return CSV 文件
     */
    @GetMapping("/export")
    @PreAuthorize("hasAuthority('resource:overview:export')")
    public ResponseEntity<byte[]> export() {
        String content = materialService.exportMaterialsCsv();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"resource-overview.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content.getBytes(StandardCharsets.UTF_8));
    }
}

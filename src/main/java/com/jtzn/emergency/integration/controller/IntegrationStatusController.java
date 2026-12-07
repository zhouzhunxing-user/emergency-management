package com.jtzn.emergency.integration.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.integration.entity.IntegrationOutboundLog;
import com.jtzn.emergency.integration.entity.IntegrationSyncLog;
import com.jtzn.emergency.integration.pojo.IntegrationCapabilityVO;
import com.jtzn.emergency.integration.pojo.IntegrationPushResultVO;
import com.jtzn.emergency.integration.service.IntegrationImportService;
import com.jtzn.emergency.integration.service.IntegrationOutboundLogService;
import com.jtzn.emergency.integration.service.IntegrationStatusService;
import com.jtzn.emergency.integration.service.IntegrationSyncLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 外部接入状态、同步记录与手工导入。
 */
@RestController
@RequestMapping("/emgIntegration")
@RequiredArgsConstructor
public class IntegrationStatusController {

    private final IntegrationStatusService statusService;
    private final IntegrationSyncLogService syncLogService;
    private final IntegrationOutboundLogService outboundLogService;
    private final IntegrationImportService importService;

    /**
     * 全部外部能力的真实接入状态。
     *
     * @return 能力状态
     */
    @GetMapping("/status")
    @PreAuthorize("hasAuthority('emg:config:integration:view')")
    public ApiResult<List<IntegrationCapabilityVO>> status() {
        return ApiResult.ok(statusService.status());
    }

    /**
     * 入站同步批次记录。
     *
     * @param capability 能力编码，可空
     * @param limit      条数
     * @return 批次日志
     */
    @GetMapping("/sync-logs")
    @PreAuthorize("hasAuthority('emg:config:integration:log')")
    public ApiResult<List<IntegrationSyncLog>> syncLogs(
            @RequestParam(required = false) String capability,
            @RequestParam(required = false) Integer limit) {
        return ApiResult.ok(syncLogService.list(capability, limit));
    }

    /**
     * 出站调用记录。
     *
     * @param capability 能力编码，可空
     * @param limit      条数
     * @return 出站日志
     */
    @GetMapping("/outbound-logs")
    @PreAuthorize("hasAuthority('emg:config:integration:log')")
    public ApiResult<List<IntegrationOutboundLog>> outboundLogs(
            @RequestParam(required = false) String capability,
            @RequestParam(required = false) Integer limit) {
        return ApiResult.ok(outboundLogService.list(capability, limit));
    }

    /**
     * 手工导入外部数据。
     *
     * @param capability 能力编码
     * @param file       按模板填写的文件
     * @return 导入结果
     */
    @PostMapping("/import/{capability}")
    @PreAuthorize("hasAuthority('emg:config:integration:import')")
    public ApiResult<IntegrationPushResultVO> importData(@PathVariable String capability,
                                                         @RequestParam("file") MultipartFile file) {
        return ApiResult.ok(importService.importData(capability, file));
    }

    /**
     * 下载手工导入模板。
     *
     * @param capability 能力编码
     * @return 模板文件
     */
    @GetMapping("/import/{capability}/template")
    @PreAuthorize("hasAuthority('emg:config:integration:import')")
    public ResponseEntity<byte[]> template(@PathVariable String capability) {
        IntegrationImportService.TemplateFile template = importService.template(capability);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + template.fileName() + "\"")
                .contentType(MediaType.parseMediaType(template.contentType()))
                .body(template.content());
    }
}

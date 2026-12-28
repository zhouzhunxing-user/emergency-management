package com.jtzn.emergency.visualization.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.visualization.entity.Report;
import com.jtzn.emergency.visualization.pojo.request.ConfirmReportRequest;
import com.jtzn.emergency.visualization.pojo.request.GenerateReportRequest;
import com.jtzn.emergency.visualization.pojo.request.ReportEditRequest;
import com.jtzn.emergency.visualization.pojo.request.ReportPageQuery;
import com.jtzn.emergency.visualization.pojo.request.StatReportRequest;
import com.jtzn.emergency.visualization.pojo.response.StatReportPreviewVO;
import com.jtzn.emergency.visualization.service.ReportExportService;
import com.jtzn.emergency.visualization.service.ReportService;
import com.jtzn.emergency.visualization.service.StatReportService;
import lombok.RequiredArgsConstructor;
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

/**
 * 报表与报告接口，权限见《开发总纲》4.9 节。
 */
@RestController
@RequestMapping("/emgReport")
@RequiredArgsConstructor
public class ReportController {

    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final ReportService reportService;
    private final ReportExportService exportService;
    private final StatReportService statReportService;

    @PostMapping("/page")
    @PreAuthorize("hasAnyAuthority('visual:report:list', 'emg:visual:report:list', 'emg:approval:center:list', 'emg:approval:center:handle', 'eval:task:view', 'eval:report:generate', 'emg:evaluation:overview:list', 'emg:evaluation:system:list', 'emg:evaluation:capability:list', 'emg:evaluation:plan:list', 'emg:evaluation:effect:list', 'emg:evaluation:loss:list')")
    public ApiResult<PageResult<Report>> page(@RequestBody(required = false) ReportPageQuery request) {
        return ApiResult.ok(reportService.page(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('visual:report:list', 'emg:visual:report:list', 'emg:approval:center:list', 'emg:approval:center:handle', 'eval:task:view', 'eval:report:generate', 'emg:evaluation:overview:list', 'emg:evaluation:system:list', 'emg:evaluation:capability:list', 'emg:evaluation:plan:list', 'emg:evaluation:effect:list', 'emg:evaluation:loss:list')")
    public ApiResult<Report> detail(@PathVariable Long id) {
        return ApiResult.ok(reportService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('visual:report:generate')")
    public ApiResult<Long> generate(@RequestBody GenerateReportRequest request) {
        return ApiResult.ok(reportService.generate(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('visual:report:edit')")
    public ApiResult<Void> update(@PathVariable Long id, @RequestBody ReportEditRequest request) {
        reportService.update(id, request);
        return ApiResult.ok();
    }

    @PostMapping("/{id}/resync")
    @PreAuthorize("hasAnyAuthority('visual:report:edit', 'eval:report:generate')")
    public ApiResult<Void> resync(@PathVariable Long id) {
        reportService.resyncDraft(id);
        return ApiResult.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('visual:report:edit', 'eval:report:generate')")
    public ApiResult<Void> deleteDraft(@PathVariable Long id) {
        reportService.deleteDraft(id);
        return ApiResult.ok();
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAnyAuthority('visual:report:edit', 'visual:report:confirm', 'eval:report:generate')")
    public ApiResult<Void> submit(@PathVariable Long id, @RequestBody(required = false) ConfirmReportRequest request) {
        reportService.submitForApproval(id, request == null ? null : request.getNote());
        return ApiResult.ok();
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAnyAuthority('visual:report:confirm', 'visual:report:archive')")
    public ApiResult<Void> confirm(@PathVariable Long id, @RequestBody(required = false) ConfirmReportRequest request) {
        reportService.confirm(id, request == null ? null : request.getNote(),
                request != null && Boolean.TRUE.equals(request.getArchiveNow()));
        return ApiResult.ok();
    }

    @PostMapping("/{id}/revoke")
    @PreAuthorize("hasAnyAuthority('visual:report:confirm', 'visual:report:archive', 'visual:report:edit', 'eval:report:generate')")
    public ApiResult<Void> revoke(@PathVariable Long id) {
        reportService.revoke(id);
        return ApiResult.ok();
    }

    @PostMapping("/{id}/archive")
    @PreAuthorize("hasAuthority('visual:report:archive')")
    public ApiResult<Void> archive(@PathVariable Long id) {
        reportService.archive(id);
        return ApiResult.ok();
    }

    @GetMapping("/{id}/export/word")
    @PreAuthorize("hasAuthority('visual:report:export')")
    public ResponseEntity<byte[]> exportWord(@PathVariable Long id) {
        Report report = reportService.get(id);
        byte[] content = exportService.word(report);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"report-" + report.getReportNo() + ".docx\"")
                .contentType(MediaType.parseMediaType(DOCX))
                .body(content);
    }

    /**
     * 导出真实 PDF 存档文件（含中文字体自动探测与兜底）。
     *
     * @param id 报告ID
     * @return PDF 字节流
     */
    @GetMapping("/{id}/export/pdf")
    @PreAuthorize("hasAuthority('visual:report:export')")
    public ResponseEntity<byte[]> exportPdf(@PathVariable Long id) {
        Report report = reportService.get(id);
        byte[] content = exportService.pdf(report);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"report-" + report.getReportNo() + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(content);
    }

    @GetMapping("/{id}/print")
    @PreAuthorize("hasAuthority('visual:report:export')")
    public ApiResult<Report> print(@PathVariable Long id) {
        return ApiResult.ok(reportService.printData(id));
    }

    @PostMapping("/upload")
    @PreAuthorize("hasAuthority('visual:report:upload')")
    public ApiResult<Long> upload(@RequestParam String title,
                                  @RequestParam(required = false) String reportType,
                                  @RequestParam("file") MultipartFile file) {
        return ApiResult.ok(reportService.uploadExternal(title, reportType, file));
    }

    @PostMapping("/{id}/replace-file")
    @PreAuthorize("hasAnyAuthority('visual:report:upload', 'visual:report:edit')")
    public ApiResult<Void> replaceFile(@PathVariable Long id,
                                       @RequestParam("file") MultipartFile file) {
        reportService.replaceExternalFile(id, file);
        return ApiResult.ok();
    }

    @PostMapping("/stat/preview")
    @PreAuthorize("hasAnyAuthority('visual:report:list', 'emg:visual:report:list')")
    public ApiResult<StatReportPreviewVO> statPreview(@RequestBody StatReportRequest request) {
        return ApiResult.ok(statReportService.preview(request));
    }

    @PostMapping("/stat/export")
    @PreAuthorize("hasAnyAuthority('visual:export', 'visual:report:export')")
    public ResponseEntity<byte[]> statExport(@RequestBody StatReportRequest request) {
        String format = request != null && request.getFormat() != null
                ? request.getFormat().strip().toUpperCase(java.util.Locale.ROOT) : "EXCEL";
        byte[] content = statReportService.exportByFormat(request);
        if ("WORD".equals(format) || "DOCX".equals(format)) {
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"stat-report.docx\"")
                    .contentType(MediaType.parseMediaType(DOCX))
                    .body(content);
        }
        if ("PDF".equals(format)) {
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"stat-report.pdf\"")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(content);
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"stat-report.xlsx\"")
                .contentType(MediaType.parseMediaType(XLSX))
                .body(content);
    }
}

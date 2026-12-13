package com.jtzn.emergency.system.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.system.log.OperationLogArchiveJob;
import com.jtzn.emergency.system.pojo.request.OperationLogQueryRequest;
import com.jtzn.emergency.system.pojo.response.OperationLogVO;
import com.jtzn.emergency.system.service.SysOperationLogService;
import jakarta.annotation.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 审计日志接口：只提供查询、导出、归档，不提供修改与删除。
 */
@RestController
@RequestMapping("/sys/audit")
public class SysOperationLogController {

    /** 单次导出最大条数 */
    private static final int EXPORT_LIMIT = 5000;




    @Resource
    private SysOperationLogService operationLogService;

    @Resource
    private OperationLogArchiveJob archiveJob;

    @GetMapping("/archive-policy")
    @PreAuthorize("hasAuthority('sys:audit:archive')")
    public ApiResult<OperationLogArchiveJob.Policy> archivePolicy() {
        return ApiResult.ok(archiveJob.policy());
    }

    /**
     * 分页查询
     *
     * @param param 查询参数
     * @return 分页结果
     */
    @PostMapping("/page")
    @PreAuthorize("hasAuthority('sys:audit:list')")
    public ApiResult<IPage<OperationLogVO>> page(@RequestBody OperationLogQueryRequest param) {
        return ApiResult.ok(operationLogService.page(param));
    }

    /**
     * 统计可归档条数
     *
     * @param beforeDays 保留天数
     * @return 可归档条数
     */
    @GetMapping("/archivable")
    @PreAuthorize("hasAuthority('sys:audit:archive')")
    public ApiResult<Long> archivable(@RequestParam(defaultValue = "90") int beforeDays) {
        return ApiResult.ok(operationLogService.countArchivable(beforeDays));
    }

    /**
     * 归档到期日志
     *
     * @param beforeDays 保留天数
     * @return 实际归档条数
     */
    @PostMapping("/archive")
    @PreAuthorize("hasAuthority('sys:audit:archive')")
    public ApiResult<Integer> archive(@RequestParam(defaultValue = "90") int beforeDays) {
        return ApiResult.ok(operationLogService.archive(beforeDays));
    }

    /**
     * 导出当前筛选条件下的日志
     *
     * @param param 查询参数
     * @return CSV 文件
     */
    @GetMapping("/export")
    @PreAuthorize("hasAuthority('sys:audit:export')")
    public ResponseEntity<byte[]> export(OperationLogQueryRequest param) {
        List<OperationLogVO> rows = operationLogService.listForExport(param, EXPORT_LIMIT);
        String fileName = "审计日志-" + LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + ".csv";
        String encodedName = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedName)
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(toCsv(rows).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 生成 CSV 文本，带 BOM 便于 Excel 识别中文。
     *
     * @param rows 日志列表
     * @return CSV 文本
     */
    private String toCsv(List<OperationLogVO> rows) {
        StringBuilder builder = new StringBuilder("\uFEFF");
        builder.append("操作时间,操作人,机构,班次,模块,动作,对象类型,对象标识,操作摘要,结果,失败原因,耗时(ms),IP,请求路径\n");
        for (OperationLogVO row : rows) {
            builder.append(csv(row.getCreateTime() == null ? null
                            : row.getCreateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")))).append(',')
                    .append(csv(row.getOperatorName())).append(',')
                    .append(csv(row.getOrgName())).append(',')
                    .append(csv(row.getShiftName())).append(',')
                    .append(csv(row.getModule())).append(',')
                    .append(csv(row.getAction())).append(',')
                    .append(csv(row.getObjectType())).append(',')
                    .append(csv(row.getObjectLabel())).append(',')
                    .append(csv(row.getSummary())).append(',')
                    .append(csv(Integer.valueOf(1).equals(row.getResult()) ? "成功" : "失败")).append(',')
                    .append(csv(row.getErrorMsg())).append(',')
                    .append(csv(row.getDurationMs() == null ? null : String.valueOf(row.getDurationMs()))).append(',')
                    .append(csv(row.getClientIp())).append(',')
                    .append(csv(row.getRequestUri())).append('\n');
        }
        return builder.toString();
    }

    /**
     * 转义 CSV 单元格。
     *
     * @param value 原值
     * @return 转义后的值
     */
    private String csv(String value) {
        if (value == null) {
            return "";
        }
        // 避免用户可控的字段被电子表格识别为公式。
        String stripped = value.stripLeading();
        if (value.startsWith("\t") || value.startsWith("\r") || value.startsWith("\n")
                || (!stripped.isEmpty() && "=+-@".indexOf(stripped.charAt(0)) >= 0)) value = "'" + value;
        String escaped = value.replace("\"", "\"\"");
        return "\"" + escaped + "\"";
    }
}

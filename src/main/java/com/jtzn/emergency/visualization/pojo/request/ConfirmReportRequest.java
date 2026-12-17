package com.jtzn.emergency.visualization.pojo.request;

import lombok.Data;

/**
 * 报告确认意见。
 */
@Data
public class ConfirmReportRequest {

    /** 确认意见 */
    private String note;

    /** 是否在审核确认后直接归档（需具备 visual:report:archive 权限） */
    private Boolean archiveNow;
}

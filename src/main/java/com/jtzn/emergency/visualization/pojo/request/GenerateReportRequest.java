package com.jtzn.emergency.visualization.pojo.request;

import lombok.Data;

/**
 * 生成报告草稿的请求。
 */
@Data
public class GenerateReportRequest {

    /** 报告类型，见 4.4.1 节；为空时按评估任务类型推导 */
    private String reportType;
    /** 关联的评估任务ID */
    private Long taskId;
    /** 可选的标题覆盖 */
    private String title;
    /** 可选的摘要覆盖 */
    private String summary;
}

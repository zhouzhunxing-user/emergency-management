package com.jtzn.emergency.visualization.pojo.request;

import lombok.Data;

/**
 * 报告分页查询条件。
 */
@Data
public class ReportPageQuery {

    /** 标题或报告编号关键字 */
    private String keyword;
    /** 报告类型 */
    private String reportType;
    /** 状态：DRAFT、CONFIRMED、ARCHIVED */
    private String status;
    /** 页码，从 1 开始 */
    private Integer pageNum;
    /** 每页条数 */
    private Integer pageSize;
}

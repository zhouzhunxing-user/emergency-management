package com.jtzn.emergency.system.pojo.request;

import lombok.Data;

import java.time.LocalDate;

/**
 * 审计日志查询参数。
 */
@Data
public class OperationLogQueryRequest {

    /** 开始日期（含当天） */
    private LocalDate startDate;

    /** 结束日期（含当天） */
    private LocalDate endDate;

    /** 关键字：操作人、对象标识、操作摘要 */
    private String keyword;

    /** 模块 */
    private String module;

    /** 动作 */
    private String action;

    /** 结果：1成功，0失败 */
    private Integer result;

    /** 是否包含已归档日志 */
    private Boolean includeArchived = false;

    /** 当前页 */
    private Integer pageNum = 1;

    /** 每页大小，小于等于 0 时查全部 */
    private Integer pageSize = 20;
}

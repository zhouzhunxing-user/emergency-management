package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import lombok.Data;

/**
 * 信息记录顶部统计
 */
@Data
public class DutyRecordSummaryVO {

    /** 今日新增 */
    private Long today;

    /** 待处理 */
    private Long pending;

    /** 我的事项 */
    private Long mine;

    /** 未闭环 */
    private Long unclosed;

    /** 重点关注 */
    private Long focus;
}

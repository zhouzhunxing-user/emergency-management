package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 信息记录类型计数响应。
 */
@Data
public class DutyRecordTypeCountVO {

    /** 当前范围总数 */
    private long total;

    /** 未闭环数量 */
    private long open;

    /** 重点关注数量 */
    private long focus;

    /** 待复核数量 */
    private long reviewPending;

    /** 按类型计数 */
    private Map<String, Long> counts = new LinkedHashMap<>();
}

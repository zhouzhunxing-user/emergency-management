package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import lombok.Data;

/** 机构可读范围内一个自然时段（或时段与号码组合）的语音记录统计。 */
@Data
public class DutyVoiceStatsVO {
    /** 时段起始日，格式 yyyy-MM-dd。 */
    private String periodStart;
    /** 来电号码，未记录为 null。仅按号码展开时返回。 */
    private String contactNumber;
    /** 来电记录数，含未登记及手工补录。 */
    private long callCount;
    /** 待登记记录数。 */
    private long waitingCount;
    /** 已登记记录数。 */
    private long registeredCount;
    /** 已忽略记录数，保证 待登记 + 已登记 + 已忽略 = 总记录数。 */
    private long ignoredCount;
    /** 手工补录记录数。 */
    private long manualCount;
    /** 初始化来电记录数。 */
    private long demoCount;
}

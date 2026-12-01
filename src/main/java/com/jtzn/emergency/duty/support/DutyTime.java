package com.jtzn.emergency.duty.support;

import java.time.ZoneId;

/** 值守业务日期和墙上时间统一按北京时间计算。 */
public final class DutyTime {
    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private DutyTime() { }
}

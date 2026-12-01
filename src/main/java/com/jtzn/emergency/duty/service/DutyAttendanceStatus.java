package com.jtzn.emergency.duty.service;

import java.util.Set;

public final class DutyAttendanceStatus {
    private static final Set<String> EXCEPTION_STATUS = Set.of("LATE", "EARLY", "ABSENT");

    private DutyAttendanceStatus() {
    }

    public static boolean isException(String status, Integer late, Integer early) {
        return status != null && (EXCEPTION_STATUS.contains(status) || ("NORMAL".equals(status)
                && ((late != null && late > 0) || (early != null && early > 0))));
    }
}

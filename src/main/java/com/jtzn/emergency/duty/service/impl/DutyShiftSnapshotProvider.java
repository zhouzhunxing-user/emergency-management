package com.jtzn.emergency.duty.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.duty.entity.DutyShift;
import com.jtzn.emergency.duty.mapper.DutyShiftMapper;
import com.jtzn.emergency.system.log.ShiftSnapshotProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

/**
 * 当前班次快照提供者实现：按机构启用班次与当前时刻匹配。
 */
@Service
@RequiredArgsConstructor
public class DutyShiftSnapshotProvider implements ShiftSnapshotProvider {

    private final DutyShiftMapper shiftMapper;

    @Override
    public String currentShiftName(Long orgId) {
        if (orgId == null) {
            return null;
        }
        List<DutyShift> shifts = shiftMapper.selectList(new LambdaQueryWrapper<DutyShift>()
                .eq(DutyShift::getOrgId, orgId)
                .eq(DutyShift::getStatus, 1)
                .orderByAsc(DutyShift::getSortOrder));
        LocalTime now = LocalTime.now(ZoneId.of("Asia/Shanghai"));
        return shifts.stream()
                .filter(shift -> covers(shift, now))
                .map(DutyShift::getShiftName)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    /**
     * 判断班次是否覆盖当前时刻，兼容跨天班次。
     *
     * @param shift 班次
     * @param time  时刻
     * @return 是否覆盖
     */
    private boolean covers(DutyShift shift, LocalTime time) {
        if (shift.getStartTime() == null || shift.getEndTime() == null) {
            return false;
        }
        if (Integer.valueOf(1).equals(shift.getCrossDay())) {
            return !time.isBefore(shift.getStartTime()) || time.isBefore(shift.getEndTime());
        }
        return !time.isBefore(shift.getStartTime()) && time.isBefore(shift.getEndTime());
    }
}

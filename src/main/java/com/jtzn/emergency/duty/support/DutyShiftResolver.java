package com.jtzn.emergency.duty.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.duty.entity.DutyShift;
import com.jtzn.emergency.duty.mapper.DutyShiftMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;

/**
 * 值守班次软归属解析器：按机构与发生时间匹配启用班次，统一记录、通话、巡查的班次快照口径。
 *
 * <p>匹配不到班次时返回 {@code shiftId = null}、{@code shiftName = "未匹配班次"}，绝不抛异常阻断业务。</p>
 */
@Component
@RequiredArgsConstructor
public class DutyShiftResolver {

    /** 未匹配班次时的名称快照 */
    public static final String UNMATCHED_SHIFT_NAME = "未匹配班次";

    private final DutyShiftMapper shiftMapper;

    /**
     * 解析发生时间对应的班次快照。
     *
     * @param orgId           机构ID，为空时直接返回未匹配结果
     * @param happenTime      业务发生时间，为空时按当前时间兜底
     * @param explicitShiftId 显式指定的班次ID，非空且属于当前机构时优先采用
     * @return 班次快照，永不为空
     */
    public ResolvedShift resolve(Long orgId, LocalDateTime happenTime, Long explicitShiftId) {
        LocalDateTime time = happenTime == null ? LocalDateTime.now(DutyTime.BUSINESS_ZONE) : happenTime;
        DutyShift shift = findExplicitShift(orgId, explicitShiftId);
        if (shift == null) {
            shift = findCoveringShift(orgId, time.toLocalTime());
        }
        if (shift == null) {
            return new ResolvedShift(null, time.toLocalDate(), UNMATCHED_SHIFT_NAME);
        }
        return new ResolvedShift(shift.getShiftId(), resolveShiftDate(shift, time), shift.getShiftName());
    }

    private DutyShift findExplicitShift(Long orgId, Long explicitShiftId) {
        if (orgId == null || explicitShiftId == null) {
            return null;
        }
        DutyShift selected = shiftMapper.selectById(explicitShiftId);
        // 显式指定但已停用的班次不采用，自动降级为按时间匹配启用班次
        return selected != null
                && Objects.equals(selected.getOrgId(), orgId)
                && Integer.valueOf(1).equals(selected.getStatus()) ? selected : null;
    }

    private DutyShift findCoveringShift(Long orgId, LocalTime time) {
        if (orgId == null) {
            return null;
        }
        List<DutyShift> shifts = shiftMapper.selectList(new LambdaQueryWrapper<DutyShift>()
                .eq(DutyShift::getOrgId, orgId)
                .eq(DutyShift::getStatus, 1)
                .orderByAsc(DutyShift::getSortOrder));
        return shifts.stream().filter(item -> covers(item, time)).findFirst().orElse(null);
    }

    /**
     * 计算班次日期：跨天夜班次日凌晨段归属前一日值班日期。
     */
    private LocalDate resolveShiftDate(DutyShift shift, LocalDateTime happenTime) {
        LocalDate shiftDate = happenTime.toLocalDate();
        if (Integer.valueOf(1).equals(shift.getCrossDay())
                && shift.getEndTime() != null
                && happenTime.toLocalTime().isBefore(shift.getEndTime())) {
            shiftDate = shiftDate.minusDays(1);
        }
        return shiftDate;
    }

    /**
     * 判断班次时段是否覆盖指定时刻，兼容跨天班次。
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

    /**
     * 班次解析结果快照。
     *
     * @param shiftId   班次ID，未匹配时为 null
     * @param shiftDate 班次日期
     * @param shiftName 班次名称快照，未匹配时为「未匹配班次」
     */
    public record ResolvedShift(Long shiftId, LocalDate shiftDate, String shiftName) {
    }
}

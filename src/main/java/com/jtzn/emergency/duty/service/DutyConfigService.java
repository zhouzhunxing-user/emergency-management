package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.duty.entity.DutyAttendanceRule;
import com.jtzn.emergency.duty.entity.DutyShift;
import com.jtzn.emergency.duty.entity.DutySpecialDate;
import com.jtzn.emergency.duty.pojo.request.dutyConfig.DutyAttendanceRuleRequest;
import com.jtzn.emergency.duty.pojo.request.dutyConfig.DutyShiftRequest;
import com.jtzn.emergency.duty.pojo.request.dutyConfig.DutySpecialDateRequest;

import java.util.List;

/**
 * 值守业务配置服务。
 */
public interface DutyConfigService {

    List<DutyShift> listShifts();

    void addShift(DutyShiftRequest request);

    void updateShift(DutyShiftRequest request);

    void deleteShift(Long shiftId);

    DutyAttendanceRule getAttendanceRule();

    /** 指定机构的考勤规则，未配置时返回默认值；供审批、推送等无当前机构上下文的场景使用。 */
    DutyAttendanceRule getAttendanceRule(Long orgId);

    void saveAttendanceRule(DutyAttendanceRuleRequest request);

    List<DutySpecialDate> listSpecialDates();

    void addSpecialDate(DutySpecialDateRequest request);

    void updateSpecialDate(DutySpecialDateRequest request);

    void deleteSpecialDate(Long specialDateId);
}

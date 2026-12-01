package com.jtzn.emergency.duty.pojo.response.dutySchedule;

import com.jtzn.emergency.duty.entity.DutyGroup;
import com.jtzn.emergency.duty.entity.DutyShift;
import lombok.Data;

import java.util.List;

/**
 * 排班页面基础数据。
 */
@Data
public class DutyScheduleMetaVO {

    /** 当前机构可用班次 */
    private List<DutyShift> shifts;

    /** 当前机构班组 */
    private List<DutyGroup> groups;
}

package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.duty.entity.DutySchedule;
import org.apache.ibatis.annotations.Mapper;

/**
 * 月度排班 Mapper。
 */
@Mapper
public interface DutyScheduleMapper extends BaseMapper<DutySchedule> {
}

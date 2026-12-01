package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.duty.entity.DutyAttendanceSyncLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 考勤同步日志 Mapper。
 */
@Mapper
public interface DutyAttendanceSyncLogMapper extends BaseMapper<DutyAttendanceSyncLog> {
}

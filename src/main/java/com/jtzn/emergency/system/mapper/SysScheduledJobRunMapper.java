package com.jtzn.emergency.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.system.entity.SysScheduledJobRun;
import org.apache.ibatis.annotations.Mapper;

/**
 * 定时任务执行流水 Mapper。
 */
@Mapper
public interface SysScheduledJobRunMapper extends BaseMapper<SysScheduledJobRun> {
}

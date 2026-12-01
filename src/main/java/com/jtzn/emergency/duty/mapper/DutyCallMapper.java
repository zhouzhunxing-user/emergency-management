package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jtzn.emergency.duty.entity.DutyCall;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyVoiceStatsVO;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.Set;

/**
 * 通信受理 Mapper
 */
public interface DutyCallMapper extends BaseMapper<DutyCall> {
    /** 按业务时段聚合语音来电；分页单位是统计分组，不是原始来电。 */
    IPage<DutyVoiceStatsVO> selectVoiceStats(Page<DutyVoiceStatsVO> page,
                                           @Param("orgIds") Set<Long> orgIds,
                                           @Param("from") LocalDateTime from,
                                           @Param("to") LocalDateTime to,
                                           @Param("granularity") String granularity,
                                           @Param("byNumber") boolean byNumber,
                                           @Param("number") String number);
}

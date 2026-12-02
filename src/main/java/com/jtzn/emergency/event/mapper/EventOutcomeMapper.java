package com.jtzn.emergency.event.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.event.entity.EventOutcome;
import org.apache.ibatis.annotations.Mapper;

/**
 * 事件处置结果 Mapper。
 */
@Mapper
public interface EventOutcomeMapper extends BaseMapper<EventOutcome> {
}

package com.jtzn.emergency.plan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Select;
import com.jtzn.emergency.plan.entity.PlanEvent;

/**
 * 预案事件 Mapper。
 */
public interface PlanEventMapper extends BaseMapper<PlanEvent> {

    /**
     * 查询含已逻辑删除记录的最大主键，供单号生成时防撞号。
     *
     * @return 最大主键，无记录时为 0
     */
    @Select("SELECT COALESCE(MAX(`event_id`), 0) FROM `emg_plan_event`")
    Long selectMaxId();
}

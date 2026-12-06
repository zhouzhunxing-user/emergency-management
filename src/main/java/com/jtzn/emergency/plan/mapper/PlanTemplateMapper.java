package com.jtzn.emergency.plan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Select;
import com.jtzn.emergency.plan.entity.PlanTemplate;

/**
 * 预案模板 Mapper。
 */
public interface PlanTemplateMapper extends BaseMapper<PlanTemplate> {

    /**
     * 查询含已逻辑删除记录的最大主键，供单号生成时防撞号。
     *
     * @return 最大主键，无记录时为 0
     */
    @Select("SELECT COALESCE(MAX(`template_id`), 0) FROM `emg_plan_template`")
    Long selectMaxId();
}

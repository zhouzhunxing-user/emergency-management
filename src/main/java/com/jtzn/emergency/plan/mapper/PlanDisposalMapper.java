package com.jtzn.emergency.plan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Select;
import com.jtzn.emergency.plan.entity.PlanDisposal;

/**
 * 处置方案 Mapper。
 */
public interface PlanDisposalMapper extends BaseMapper<PlanDisposal> {

    /**
     * 查询含已逻辑删除记录的最大主键，供单号生成时防撞号。
     *
     * @return 最大主键，无记录时为 0
     */
    @Select("SELECT COALESCE(MAX(`disposal_id`), 0) FROM `emg_plan_disposal`")
    Long selectMaxId();
}

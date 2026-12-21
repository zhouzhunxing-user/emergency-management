package com.jtzn.emergency.evaluation.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.evaluation.entity.EvalTask;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface EvalTaskMapper extends BaseMapper<EvalTask> {

    /**
     * 查询指定前缀下最大的任务单号，包含已逻辑删除记录，避免删任务后撞唯一键。
     *
     * @param prefix 单号前缀
     * @return 最大单号，无记录时为空
     */
    @Select("SELECT task_no FROM emg_eval_task WHERE task_no LIKE CONCAT(#{prefix}, '%') "
            + "ORDER BY LENGTH(task_no) DESC, task_no DESC LIMIT 1 FOR UPDATE")
    String selectMaxTaskNo(@Param("prefix") String prefix);

    /**
     * 查询指定前缀+月份模式下已占用的最大尾部序号（含已逻辑删除记录），防止号段重置后撞唯一键。
     *
     * @param pattern LIKE 模式，如 {@code SS-202612-%}
     * @return 最大序号，无记录时返回 0
     */
    @Select("SELECT COALESCE(MAX(CAST(SUBSTRING_INDEX(task_no, '-', -1) AS UNSIGNED)), 0) "
            + "FROM emg_eval_task WHERE task_no LIKE #{pattern}")
    Integer selectMaxMonthlySeq(@Param("pattern") String pattern);
}

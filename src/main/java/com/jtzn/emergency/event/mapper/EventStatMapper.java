package com.jtzn.emergency.event.mapper;

import com.jtzn.emergency.event.pojo.request.EventStatQuery;
import com.jtzn.emergency.event.pojo.response.EventStatRowVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * 事件统计 SQL：全部统计口径的唯一取数入口。
 */
@Mapper
public interface EventStatMapper {

    /**
     * 核心指标与样本数。
     *
     * @param query 查询条件
     * @return 指标行
     */
    Map<String, Object> selectSummary(@Param("q") EventStatQuery query);

    /**
     * 按时间粒度的趋势。
     *
     * @param query 查询条件
     * @return 每个期间一行
     */
    List<Map<String, Object>> selectTrend(@Param("q") EventStatQuery query);

    /**
     * 按分组方式统计。
     *
     * @param query 查询条件
     * @return 分组行
     */
    List<Map<String, Object>> selectGroups(@Param("q") EventStatQuery query);

    /**
     * 按原始区域汇总。
     *
     * @param query 查询条件
     * @return 区域行
     */
    List<Map<String, Object>> selectRegionAggregates(@Param("q") EventStatQuery query);

    /**
     * 按区域与类别统计，用于推导首要事件类别。
     *
     * @param query 查询条件
     * @return 区域类别行
     */
    List<Map<String, Object>> selectRegionCategoryCounts(@Param("q") EventStatQuery query);

    /**
     * 下钻事件分页。
     *
     * @param query  查询条件
     * @param offset 偏移
     * @param limit  条数
     * @return 事件行
     */
    List<EventStatRowVO> selectEventPage(@Param("q") EventStatQuery query,
                                        @Param("offset") int offset, @Param("limit") int limit);

    /**
     * 满足条件的事件总数。
     *
     * @param query 查询条件
     * @return 总数
     */
    long countEvents(@Param("q") EventStatQuery query);

    /**
     * 已确认的处置效果评估任务数。
     *
     * @param query 查询条件
     * @return 任务数
     */
    long countEffectTasks(@Param("q") EventStatQuery query);

    /**
     * 当前筛选条件下出现的事件类别。
     *
     * @param query 查询条件
     * @return 类别列表
     */
    List<String> selectDistinctCategories(@Param("q") EventStatQuery query);
}

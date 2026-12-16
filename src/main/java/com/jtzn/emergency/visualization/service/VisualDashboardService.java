package com.jtzn.emergency.visualization.service;

import com.jtzn.emergency.common.scope.BizScope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 综合态势「应急资源与体系全景」：聚合跨模块轻量宏观指标。
 * <p>
 * 领导驾驶舱一眼看全局：物资预警数、已审救援队伍数、已发布预案数、本年评估平均分。
 * 全部按当前会话可读机构范围统计，含下级视角自动展开到分机构。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VisualDashboardService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final BizScope bizScope;
    private final NamedParameterJdbcTemplate jdbc;

    /**
     * 跨模块宏观概览。
     *
     * @return 全景指标
     */
    public Map<String, Object> panorama() {
        List<Long> orgIds = bizScope.readableOrgIds();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orgCount", orgIds.size());
        result.put("materialWarningCount", 0L);
        result.put("approvedTeamCount", 0L);
        result.put("publishedPlanCount", 0L);
        result.put("yearAvgScore", null);
        result.put("yearEvalCount", 0L);
        if (orgIds.isEmpty()) {
            return result;
        }
        MapSqlParameterSource params = new MapSqlParameterSource("orgIds", orgIds)
                .addValue("year", LocalDate.now(BUSINESS_ZONE).getYear());
        try {
            result.put("materialWarningCount", count(
                    "SELECT COUNT(*) FROM emg_resource_material WHERE deleted=0 AND status=1"
                            + " AND warn_threshold IS NOT NULL AND warn_threshold > 0"
                            + " AND quantity IS NOT NULL AND quantity <= warn_threshold"
                            + " AND org_id IN (:orgIds)", params));
            result.put("approvedTeamCount", count(
                    "SELECT COUNT(*) FROM emg_resource_rescue_team WHERE deleted=0"
                            + " AND audit_status='APPROVED' AND org_id IN (:orgIds)", params));
            result.put("publishedPlanCount", count(
                    "SELECT COUNT(*) FROM emg_plan_doc WHERE deleted=0"
                            + " AND status='PUBLISHED' AND org_id IN (:orgIds)", params));
            Map<String, Object> evalRow = jdbc.queryForMap(
                    "SELECT COUNT(*) evalCount, AVG(total_score) avgScore FROM emg_eval_task"
                            + " WHERE deleted=0 AND total_score IS NOT NULL"
                            + " AND status IN ('CONFIRMED','REPORTED','ARCHIVED')"
                            + " AND (is_history IS NULL OR is_history = 0)"
                            + " AND YEAR(create_time)=:year AND org_id IN (:orgIds)", params);
            result.put("yearEvalCount", evalRow.get("evalCount") == null ? 0L
                    : ((Number) evalRow.get("evalCount")).longValue());
            Object avg = evalRow.get("avgScore");
            result.put("yearAvgScore", avg == null ? null
                    : BigDecimal.valueOf(((Number) avg).doubleValue()).setScale(1, RoundingMode.HALF_UP));
        } catch (RuntimeException ex) {
            // 统计失败不得影响一张图主体渲染
            log.warn("综合态势全景指标统计失败", ex);
        }
        return result;
    }

    private long count(String sql, MapSqlParameterSource params) {
        Long value = jdbc.queryForObject(sql, params, Long.class);
        return value == null ? 0L : value;
    }
}

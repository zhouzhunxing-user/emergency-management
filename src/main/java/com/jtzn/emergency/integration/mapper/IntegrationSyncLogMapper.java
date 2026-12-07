package com.jtzn.emergency.integration.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.integration.entity.IntegrationSyncLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 外部能力入站同步日志 Mapper。
 */
@Mapper
public interface IntegrationSyncLogMapper extends BaseMapper<IntegrationSyncLog> {

    /**
     * 各能力各来源（PUSH / IMPORT）最新一条日志。
     * <p>
     * 用 MAX(log_id) 分组取最新，替代 LIMIT 200 的挤出式查询：
     * 高频推送不会把手工导入记录挤出窗口，反之亦然。
     *
     * @param orgIds 可读机构ID列表
     * @return 各能力各来源的最新日志
     */
    @Select("<script>"
            + "SELECT l.* FROM emg_integration_sync_log l "
            + "INNER JOIN ("
            + "  SELECT capability, source, MAX(log_id) AS max_id FROM emg_integration_sync_log "
            + "  WHERE deleted = 0 AND (org_id IS NULL"
            + "    <if test='orgIds != null and orgIds.size() > 0'>"
            + "      OR org_id IN "
            + "      <foreach collection='orgIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "    </if>) "
            + "  GROUP BY capability, source"
            + ") t ON l.log_id = t.max_id "
            + "ORDER BY l.capability, l.source"
            + "</script>")
    List<IntegrationSyncLog> selectLatestByCapability(@Param("orgIds") List<Long> orgIds);
}

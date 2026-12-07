package com.jtzn.emergency.integration.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.integration.entity.IntegrationOutboundLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 外部能力出站调用日志 Mapper。
 */
@Mapper
public interface IntegrationOutboundLogMapper extends BaseMapper<IntegrationOutboundLog> {

    /**
     * 各能力最新一条出站日志（MAX(log_id) 分组，避免高频调用把低频能力挤出窗口）。
     *
     * @param orgIds 可读机构ID列表
     * @return 各能力最新日志
     */
    @Select("<script>"
            + "SELECT l.* FROM emg_integration_outbound_log l "
            + "INNER JOIN ("
            + "  SELECT capability, MAX(log_id) AS max_id FROM emg_integration_outbound_log "
            + "  WHERE deleted = 0 AND (org_id IS NULL"
            + "    <if test='orgIds != null and orgIds.size() > 0'>"
            + "      OR org_id IN "
            + "      <foreach collection='orgIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "    </if>) "
            + "  GROUP BY capability"
            + ") t ON l.log_id = t.max_id "
            + "ORDER BY l.capability"
            + "</script>")
    List<IntegrationOutboundLog> selectLatestByCapability(@Param("orgIds") List<Long> orgIds);
}

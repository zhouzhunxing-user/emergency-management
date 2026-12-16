package com.jtzn.emergency.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.system.entity.SysOrg;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 系统机构 Mapper。
 */
@Mapper
public interface SysOrgMapper extends BaseMapper<SysOrg> {

    /** 在业务写事务开始时按机构串行化排班及其配置变更。 */
    @Select("SELECT org_id FROM sys_org WHERE org_id = #{orgId} AND deleted = 0 FOR UPDATE")
    Long lockDutyConfiguration(@Param("orgId") Long orgId);

    /**
     * 批量替换机构子树物化路径前缀。
     *
     * @param oldPath 旧路径
     * @param newPath 新路径
     * @return 更新条数
     */
    @Update("UPDATE sys_org SET org_path = REPLACE(org_path, #{oldPath}, #{newPath}) "
            + "WHERE org_path = #{oldPath} OR org_path LIKE CONCAT(#{oldPath}, '/%')")
    int updatePathPrefix(@Param("oldPath") String oldPath, @Param("newPath") String newPath);

    /**
     * 同步调整子树机构层级。
     *
     * @param pathPrefix 子树物化路径前缀
     * @param levelDelta 层级增量
     * @return 更新条数
     */
    @Update("UPDATE sys_org SET org_level = org_level + #{levelDelta} "
            + "WHERE org_path LIKE CONCAT(#{pathPrefix}, '/%') AND deleted = 0")
    int addLevelForDescendants(@Param("pathPrefix") String pathPrefix, @Param("levelDelta") int levelDelta);
}

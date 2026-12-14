package com.jtzn.emergency.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.system.entity.SysScheduledJob;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 定时任务配置 Mapper。
 */
@Mapper
public interface SysScheduledJobMapper extends BaseMapper<SysScheduledJob> {

    /**
     * 按机构与任务编码查询配置，包含已逻辑删除的行（唯一键跨 deleted，保存/重置需要复活旧行）。
     *
     * @param orgId   机构ID
     * @param jobCode 任务编码
     * @return 配置行，不存在返回 null
     */
    @Select("""
            SELECT * FROM sys_scheduled_job
            WHERE org_id = #{orgId} AND job_code = #{jobCode}
            LIMIT 1
            """)
    SysScheduledJob selectAnyByOrgAndCode(@Param("orgId") Long orgId, @Param("jobCode") String jobCode);

    /**
     * 机构覆盖行 upsert：存在则更新并复活软删除行，不存在则插入。
     * 任务名称、模块、作用域等始终沿用系统模板，仅频率与启用状态可改。
     *
     * @param orgId           机构ID
     * @param jobCode         任务编码
     * @param jobName         任务名称（取自模板）
     * @param module          所属模块（取自模板）
     * @param scopeType       作用域（取自模板）
     * @param enabled         是否启用
     * @param triggerType     触发类型
     * @param intervalMinutes 间隔分钟
     * @param dailyTime       每日时刻
     * @param sortOrder       排序（取自模板）
     * @param description     任务说明（取自模板）
     * @param updateBy        更新人
     * @return 受影响行数
     */
    @Insert("""
            INSERT INTO sys_scheduled_job
              (org_id, job_code, job_name, module, scope_type, enabled, trigger_type,
               interval_minutes, daily_time, sort_order, description, create_by, update_by, deleted)
            VALUES (#{orgId}, #{jobCode}, #{jobName}, #{module}, #{scopeType}, #{enabled}, #{triggerType},
                    #{intervalMinutes}, #{dailyTime}, #{sortOrder}, #{description}, #{updateBy}, #{updateBy}, 0)
            ON DUPLICATE KEY UPDATE
              deleted = 0,
              enabled = VALUES(enabled),
              trigger_type = VALUES(trigger_type),
              interval_minutes = VALUES(interval_minutes),
              daily_time = VALUES(daily_time),
              update_by = VALUES(update_by)
            """)
    int upsertOrgOverride(@Param("orgId") Long orgId, @Param("jobCode") String jobCode,
                          @Param("jobName") String jobName, @Param("module") String module,
                          @Param("scopeType") String scopeType, @Param("enabled") Integer enabled,
                          @Param("triggerType") String triggerType, @Param("intervalMinutes") Integer intervalMinutes,
                          @Param("dailyTime") String dailyTime, @Param("sortOrder") Integer sortOrder,
                          @Param("description") String description, @Param("updateBy") Long updateBy);

    /**
     * 逻辑删除机构覆盖行，恢复继承系统默认配置。
     *
     * @param orgId    机构ID
     * @param jobCode  任务编码
     * @param updateBy 更新人
     * @return 受影响行数
     */
    @Update("""
            UPDATE sys_scheduled_job
            SET deleted = 1, update_by = #{updateBy}, update_time = NOW()
            WHERE org_id = #{orgId} AND job_code = #{jobCode} AND deleted = 0
            """)
    int deleteOrgOverride(@Param("orgId") Long orgId, @Param("jobCode") String jobCode,
                          @Param("updateBy") Long updateBy);
}

package com.jtzn.emergency.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.system.entity.SysOperationLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

/**
 * 系统操作审计日志 Mapper。
 */
@Mapper
public interface SysOperationLogMapper extends BaseMapper<SysOperationLog> {

    @Update("""
            UPDATE sys_operation_log
            SET archived = 1, archived_at = #{now}, archive_mode = 'AUTO'
            WHERE archived = 0 AND deleted = 0 AND create_time < #{cutoff}
            ORDER BY create_time, log_id LIMIT #{batchSize}
            """)
    int archiveExpired(@Param("cutoff") LocalDateTime cutoff, @Param("now") LocalDateTime now,
                       @Param("batchSize") int batchSize);
}

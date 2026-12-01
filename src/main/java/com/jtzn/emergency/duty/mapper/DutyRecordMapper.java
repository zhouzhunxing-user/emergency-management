package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.duty.entity.DutyRecord;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 信息记录 Mapper，常规 CRUD 使用 MyBatis-Plus 内置方法
 */
public interface DutyRecordMapper extends BaseMapper<DutyRecord> {

    /**
     * 查询指定编号前缀下最大的事项编号，包含已逻辑删除记录，避免编号复用。
     *
     * @param orgId  机构ID
     * @param prefix 编号前缀
     * @return 最大编号
     */
    @Select("SELECT MAX(record_no) FROM emg_duty_record "
            + "WHERE org_id = #{orgId} AND record_no LIKE CONCAT(#{prefix}, '%')")
    String selectMaxRecordNo(@Param("orgId") Long orgId, @Param("prefix") String prefix);
}

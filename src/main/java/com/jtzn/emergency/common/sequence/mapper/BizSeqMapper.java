package com.jtzn.emergency.common.sequence.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;

/**
 * 统一号段发号 Mapper：行级原子递增，绝不借用机构表行锁。
 */
@Mapper
public interface BizSeqMapper {

    /**
     * 原子递增号段：不存在则插入 1，存在则 current_val + 1。
     * <p>
     * MySQL 的 INSERT ... ON DUPLICATE KEY UPDATE 会对唯一键行加排他锁直到事务提交，
     * 同一事务内紧接着读取即可拿到本次分配的序号，天然串行、无撞号。
     *
     * @param bizKey    号段键
     * @param orgScope  机构范围，0 为全局
     * @param periodKey 周期键 yyyyMMdd / yyyyMM
     * @param now       发号时间
     * @return 影响行数
     */
    @Insert("INSERT INTO emg_biz_seq (biz_key, org_scope, period_key, current_val, update_time) "
            + "VALUES (#{bizKey}, #{orgScope}, #{periodKey}, 1, #{now}) "
            + "ON DUPLICATE KEY UPDATE current_val = current_val + 1, update_time = #{now}")
    int increase(@Param("bizKey") String bizKey, @Param("orgScope") Long orgScope,
                 @Param("periodKey") String periodKey, @Param("now") LocalDateTime now);

    @Insert("INSERT INTO emg_biz_seq (biz_key, org_scope, period_key, current_val, update_time) "
            + "VALUES (#{bizKey}, #{orgScope}, #{periodKey}, #{floor}, #{now}) "
            + "ON DUPLICATE KEY UPDATE current_val = GREATEST(current_val, #{floor})")
    int raiseFloor(@Param("bizKey") String bizKey, @Param("orgScope") Long orgScope,
                   @Param("periodKey") String periodKey, @Param("floor") int floor,
                   @Param("now") LocalDateTime now);

    /**
     * 读取当前号段值。
     *
     * @param bizKey    号段键
     * @param orgScope  机构范围
     * @param periodKey 周期键
     * @return 当前已发到的序号，不存在返回 null
     */
    @Select("SELECT current_val FROM emg_biz_seq "
            + "WHERE biz_key = #{bizKey} AND org_scope = #{orgScope} AND period_key = #{periodKey}")
    Integer current(@Param("bizKey") String bizKey, @Param("orgScope") Long orgScope,
                    @Param("periodKey") String periodKey);
}

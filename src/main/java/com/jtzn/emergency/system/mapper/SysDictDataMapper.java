package com.jtzn.emergency.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.system.entity.SysDictData;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 字典数据 Mapper。
 */
@Mapper
public interface SysDictDataMapper extends BaseMapper<SysDictData> {

    /** 按机构、字典类型与键值查询任意行（含已逻辑删除行），用于规避唯一键撞键 */
    @Select("SELECT * FROM sys_dict_data WHERE org_id = #{orgId} AND dict_type = #{dictType} " +
            "AND dict_value = #{dictValue} LIMIT 1")
    SysDictData selectAnyByKey(@Param("orgId") Long orgId,
                               @Param("dictType") String dictType,
                               @Param("dictValue") String dictValue);

    /** 原生恢复已逻辑删除行并更新标签、排序与状态 */
    @Update("UPDATE sys_dict_data SET dict_label = #{dictLabel}, sort_order = #{sortOrder}, " +
            "status = #{status}, deleted = 0, update_by = #{updateBy}, update_time = NOW() " +
            "WHERE dict_data_id = #{id}")
    int restoreAndUpdate(@Param("id") Long id,
                         @Param("dictLabel") String dictLabel,
                         @Param("sortOrder") Integer sortOrder,
                         @Param("status") Integer status,
                         @Param("updateBy") Long updateBy);

    /** 按机构物理删除字典行（机构自定义项删除与覆盖项恢复默认统一走物理删除） */
    @Delete("DELETE FROM sys_dict_data WHERE dict_data_id = #{id} AND org_id = #{orgId}")
    int physicalDeleteByIdAndOrg(@Param("id") Long id, @Param("orgId") Long orgId);
}

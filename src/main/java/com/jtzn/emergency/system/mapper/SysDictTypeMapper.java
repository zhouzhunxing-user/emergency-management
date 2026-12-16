package com.jtzn.emergency.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.system.entity.SysDictType;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 字典类型 Mapper。
 */
@Mapper
public interface SysDictTypeMapper extends BaseMapper<SysDictType> {

    /** 按字典类型编码查询任意记录（含已逻辑删除），用于识别历史删除记录占用唯一键。 */
    @Select("SELECT * FROM sys_dict_type WHERE dict_type = #{dictType} LIMIT 1")
    SysDictType selectAnyByDictType(@Param("dictType") String dictType);
}

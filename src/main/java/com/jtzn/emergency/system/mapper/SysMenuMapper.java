package com.jtzn.emergency.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.system.entity.SysMenu;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 系统菜单 Mapper。
 */
@Mapper
public interface SysMenuMapper extends BaseMapper<SysMenu> {

    /** 按权限标识查询任意记录（含已逻辑删除），用于识别历史删除记录占用唯一键。 */
    @Select("SELECT * FROM sys_menu WHERE perms = #{perms} LIMIT 1")
    SysMenu selectAnyByPerms(@Param("perms") String perms);
}

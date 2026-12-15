package com.jtzn.emergency.system.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * 系统菜单实体，目录、页面和按钮均使用此表。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("sys_menu")
public class SysMenu extends BaseEntity {

    /** 菜单ID */
    @TableId(type = IdType.AUTO)
    private Long menuId;

    /** 上级菜单ID，顶级为0 */
    private Long parentId;

    /** 排序 */
    private Integer sortOrder;

    /** 菜单名称 */
    private String menuName;

    /** 类型：D目录，M页面，F按钮 */
    private String menuType;

    /** 路由 */
    private String route;

    /** 前端组件键 */
    private String component;

    /** 权限标识 */
    private String perms;

    /** 图标 */
    private String icon;

    /** 是否可见：1是，0否 */
    private Integer visible;

    /** 状态：1启用，0停用 */
    private Integer status;

    /** 页面是否缓存：1是，0否 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer isCache;

    /** 子菜单，非数据库字段 */
    @TableField(exist = false)
    private List<SysMenu> children = new ArrayList<>();

    /** 当前查看机构是否覆盖了该菜单，非数据库字段 */
    @TableField(exist = false)
    private Boolean customized;
}

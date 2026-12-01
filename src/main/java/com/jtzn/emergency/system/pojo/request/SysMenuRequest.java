package com.jtzn.emergency.system.pojo.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 菜单新增/编辑参数。
 */
@Data
public class SysMenuRequest {

    /** 菜单ID，编辑时必填 */
    private Long menuId;

    /** 上级菜单ID，顶级为0 */
    @NotNull(message = "上级菜单不能为空")
    private Long parentId;

    /** 排序 */
    private Integer sortOrder;

    /** 菜单名称 */
    @NotBlank(message = "菜单名称不能为空")
    @Size(max = 50, message = "菜单名称不能超过50个字符")
    private String menuName;

    /** 类型：D目录，M页面，F按钮 */
    @NotBlank(message = "菜单类型不能为空")
    private String menuType;

    /** 路由 */
    @Size(max = 200, message = "路由不能超过200个字符")
    private String route;

    /** 前端组件键 */
    @Size(max = 200, message = "组件键不能超过200个字符")
    private String component;

    /** 权限标识 */
    @Size(max = 100, message = "权限标识不能超过100个字符")
    private String perms;

    /** 图标 */
    @Size(max = 100, message = "图标不能超过100个字符")
    private String icon;

    /** 是否可见：1是，0否 */
    private Integer visible;

    /** 状态：1启用，0停用 */
    private Integer status;

    /** 页面是否缓存：1是，0否 */
    private Integer isCache;
}

package com.jtzn.emergency.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 机构级菜单覆盖配置，仅覆盖菜单名称、排序、图标、显隐与启停状态。
 */
@Data
@NoArgsConstructor
@TableName("sys_org_menu_override")
public class SysOrgMenuOverride {

    /** 覆盖记录ID */
    @TableId(type = IdType.AUTO)
    private Long overrideId;

    /** 机构ID */
    private Long orgId;

    /** 关联平台菜单ID */
    private Long menuId;

    /** 本机构自定义菜单名称 */
    private String menuName;

    /** 本机构自定义排序 */
    private Integer sortOrder;

    /** 本机构自定义图标 */
    private String icon;

    /** 本机构自定义可见性：1显示，0隐藏 */
    private Integer visible;

    /** 本机构自定义状态：1启用，0停用 */
    private Integer status;

    /** 创建者 */
    private Long createBy;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新者 */
    private Long updateBy;

    /** 更新时间 */
    private LocalDateTime updateTime;
}

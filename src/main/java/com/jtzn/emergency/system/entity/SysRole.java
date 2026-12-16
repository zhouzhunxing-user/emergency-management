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

/**
 * 系统角色实体。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("sys_role")
public class SysRole extends BaseEntity {

    /** 角色ID */
    @TableId(type = IdType.AUTO)
    private Long roleId;

    /** 所属机构ID */
    private Long orgId;

    /** 机构名称，非数据库字段 */
    @TableField(exist = false)
    private String orgName;

    /** 角色编码 */
    private String roleCode;

    /** 角色名称 */
    private String roleName;

    /** 数据范围：1全部，2本单位，3本单位及下级，4仅本人 */
    private Integer dataScope;

    /** 状态：1启用，0停用 */
    private Integer status;

    /** 备注 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;

    /** 分配用户数，非数据库字段 */
    @TableField(exist = false)
    private Integer userCount;

    /** 授权菜单数，非数据库字段 */
    @TableField(exist = false)
    private Integer menuCount;
}

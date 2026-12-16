package com.jtzn.emergency.system.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 系统用户实体。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user")
public class SysUser extends BaseEntity {

    /** 用户ID */
    @TableId(type = IdType.AUTO)
    private Long userId;

    /** 用户名 */
    private String username;

    /** 外部工号 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String externalEmployeeNo;

    /** BCrypt 密码 */
    @JsonIgnore
    private String password;

    /** 昵称 */
    private String nickName;

    /** 所属机构ID */
    private Long orgId;

    /** 所属部门ID */
    private Long deptId;

    /** 机构名称，非数据库字段 */
    @TableField(exist = false)
    private String orgName;

    /** 部门名称，非数据库字段 */
    @TableField(exist = false)
    private String deptName;

    /** 所属机构状态，认证查询投影字段 */
    @TableField(exist = false)
    private Integer homeOrgStatus;

    /** 当前机构状态，认证查询投影字段 */
    @TableField(exist = false)
    private Integer currentOrgStatus;

    /** 手机号 */
    private String phone;

    /** 状态：1启用，0停用 */
    private Integer status;
}

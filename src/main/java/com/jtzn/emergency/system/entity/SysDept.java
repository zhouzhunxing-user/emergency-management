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
 * 机构内部部门实体。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("sys_dept")
public class SysDept extends BaseEntity {

    /** 部门ID */
    @TableId(type = IdType.AUTO)
    private Long deptId;

    /** 所属机构ID */
    private Long orgId;

    /** 上级部门ID，顶级为0 */
    private Long parentId;

    /** 部门名称 */
    private String deptName;

    /** 负责人用户ID */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long leaderId;

    /** 排序 */
    private Integer sortOrder;

    /** 状态：1启用，0停用 */
    private Integer status;

    /** 负责人姓名，非数据库字段 */
    @TableField(exist = false)
    private String leaderName;

    /** 部门用户数，非数据库字段 */
    @TableField(exist = false)
    private Integer userCount;

    /** 子部门，非数据库字段 */
    @TableField(exist = false)
    private List<SysDept> children = new ArrayList<>();
}

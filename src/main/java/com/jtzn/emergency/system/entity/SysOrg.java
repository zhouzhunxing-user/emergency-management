package com.jtzn.emergency.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * 系统机构实体。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("sys_org")
public class SysOrg extends BaseEntity {

    /** 机构ID */
    @TableId(type = IdType.AUTO)
    private Long orgId;

    /** 上级机构ID，顶级为0 */
    private Long parentId;

    /** 机构物化路径，如 /1/2/4 */
    private String orgPath = "";

    /** 机构名称 */
    private String orgName;

    /** 机构层级 */
    private Integer orgLevel;

    /** 排序 */
    private Integer sortOrder;

    /** 状态：1启用，0停用 */
    private Integer status;

    /** 下级机构，非数据库字段 */
    @TableField(exist = false)
    private List<SysOrg> children = new ArrayList<>();
}

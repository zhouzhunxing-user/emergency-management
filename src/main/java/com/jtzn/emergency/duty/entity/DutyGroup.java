package com.jtzn.emergency.duty.entity;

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
 * 应急值守班组。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_duty_group")
public class DutyGroup extends BaseEntity {

    /** 班组ID */
    @TableId(type = IdType.AUTO)
    private Long groupId;

    /** 所属机构ID */
    private Long orgId;

    /** 班组名称 */
    private String groupName;

    /** 组长用户ID */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long leaderId;

    /** 排序 */
    private Integer sortOrder;

    /** 状态：1启用，0停用 */
    private Integer status;

    /** 备注 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;

    /** 组长姓名，非数据库字段 */
    @TableField(exist = false)
    private String leaderName;

    /** 组员ID，非数据库字段 */
    @TableField(exist = false)
    private List<Long> memberIds = new ArrayList<>();

    /** 组员姓名，非数据库字段 */
    @TableField(exist = false)
    private List<String> memberNames = new ArrayList<>();
}

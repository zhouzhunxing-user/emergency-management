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
 * 定时任务配置实体，对应表 sys_scheduled_job。
 * <p>
 * org_id = 0 为系统默认模板（ORG 任务）或平台级任务（GLOBAL），org_id > 0 为机构自定义覆盖。
 */
@TableName("sys_scheduled_job")
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class SysScheduledJob extends BaseEntity {

    /** 任务ID */
    @TableId(type = IdType.AUTO)
    private Long jobId;

    /** 机构ID：0=系统默认模板或平台级任务，>0=机构自定义覆盖 */
    private Long orgId;

    /** 任务唯一编码 */
    private String jobCode;

    /** 任务名称 */
    private String jobName;

    /** 所属模块：应急值守/应急资源/应急预案/应急评估/系统运维 */
    private String module;

    /** 作用域：ORG机构独立/GLOBAL平台全局 */
    private String scopeType;

    /** 是否启用：1是0否 */
    private Integer enabled;

    /** 触发类型：INTERVAL固定间隔/DAILY每日定时 */
    private String triggerType;

    /** 间隔分钟数（trigger_type=INTERVAL时生效） */
    private Integer intervalMinutes;

    /** 每日执行时刻HH:mm（trigger_type=DAILY时生效）；ALWAYS 确保 DAILY 切 INTERVAL 时能显式置回 NULL */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String dailyTime;

    /** 排序 */
    private Integer sortOrder;

    /** 任务说明 */
    private String description;
}

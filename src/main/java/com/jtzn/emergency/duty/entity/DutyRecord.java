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

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 信息记录实体，对应表 emg_duty_record
 */
@TableName("emg_duty_record")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class DutyRecord extends BaseEntity {

    /** 主键ID，自增 */
    @TableId(type = IdType.AUTO)
    private Long recordId;

    /** 事项编号 */
    private String recordNo;

    /** 记录标题 */
    private String recordTitle;

    /** 记录类型 */
    private String recordType;

    /** 关联事件ID */
    private Long eventId;

    /** 记录内容 */
    private String recordContent;

    /** 来源：SYSTEM/VOICE/CUSTOMER/PATROL/MANUAL */
    private String source;

    /** 来源编号 */
    private String sourceNo;

    /** 来源摘要 */
    private String sourceSummary;

    /** 来源业务ID */
    private Long sourceRefId;

    /** 归属当班值班员ID */
    private Long ownerId;

    /** 记录人姓名快照 */
    private String ownerName;

    /** 责任人ID */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long assigneeId;

    /** 责任人姓名快照 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String assigneeName;

    /** 所属机构ID */
    private Long orgId;

    /** 班次ID */
    private Long shiftId;

    /** 所属班次日期 */
    private LocalDate shiftDate;

    /** 班次名称快照 */
    private String shiftName;

    /** 记录状态 */
    private String recordStatus;

    /** 是否重点关注 */
    private Boolean focusFlag;

    /** 发生时间 */
    private LocalDateTime happenTime;

    /** 发生地点 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String location;

    /** 涉及单位 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String involvedUnit;

    /** 联系人 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String contactName;

    /** 联系电话 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String contactPhone;

    /** 类型扩展字段JSON */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String extraFields;

    /** 备注 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;

    /** 处理结果 */
    private String processResult;

    /** 后续要求 */
    private String processFollowUp;

    /** 办结时间 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime completedAt;

    /** 复核状态 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String reviewStatus;

    /** 最近一次复核意见 */
    private String reviewComment;

    /** 最近一次复核人ID */
    private Long reviewerId;

    /** 最近一次提交复核的处理人ID */
    private Long lastSubmitterId;

    /** 最近一次复核时间 */
    private LocalDateTime reviewedAt;

    /** 整改期限 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime correctionDeadline;

    /** 归档时间 */
    private LocalDateTime archivedAt;
}

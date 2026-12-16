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
 * 交接班交接单。
 */
@TableName("emg_duty_handover")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class DutyHandover extends BaseEntity {

    /** 交接单ID */
    @TableId(type = IdType.AUTO)
    private Long handoverId;

    /** 所属机构ID */
    private Long orgId;

    /** 交接单号 */
    private String handoverNo;

    /** 交接日期 */
    private LocalDate handoverDate;

    /** 交出班次ID */
    private Long shiftId;

    /** 交出班次名称 */
    private String shiftName;

    /** 交班值班长ID */
    private Long outgoingLeaderId;

    /** 交班值班长姓名 */
    private String outgoingLeaderName;

    /** 接班值班长ID */
    private Long incomingLeaderId;

    /** 接班值班长姓名 */
    private String incomingLeaderName;

    /** 代班说明：接班人不是排班下一班组长时填写 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String handoverNote;

    /** DRAFT/PENDING/CONFIRMED */
    private String handoverStatus;

    /** 值班记事 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String notes;

    /** 交接项总数 */
    private Integer itemTotal;

    /** 重点关注数 */
    private Integer focusTotal;

    /** 已核对数 */
    private Integer checkedTotal;

    /** 人脸核验通过 */
    private Boolean faceVerified;

    private String confirmationMethod;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime dueAt;

    /** 生成交接单时间 */
    private LocalDateTime submittedAt;

    /** 签字归档时间 */
    private LocalDateTime confirmedAt;
}

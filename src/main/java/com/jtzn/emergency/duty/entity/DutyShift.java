package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalTime;

/**
 * 应急值守班次配置。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_duty_shift")
public class DutyShift extends BaseEntity {

    /** 班次ID */
    @TableId(type = IdType.AUTO)
    private Long shiftId;

    /** 所属机构ID */
    private Long orgId;

    /** 班次名称 */
    private String shiftName;

    /** 开始时间 */
    @JsonFormat(pattern = "HH:mm:ss")
    private LocalTime startTime;

    /** 结束时间 */
    @JsonFormat(pattern = "HH:mm:ss")
    private LocalTime endTime;

    /** 是否跨天：1是，0否 */
    private Integer crossDay;

    /** 排序 */
    private Integer sortOrder;

    /** 状态：1启用，0停用 */
    private Integer status;

    /** 备注 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;
}

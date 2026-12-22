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

import java.time.LocalDate;

/**
 * 应急值守特殊日期配置。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_duty_special_date")
public class DutySpecialDate extends BaseEntity {

    /** 特殊日期ID */
    @TableId(type = IdType.AUTO)
    private Long specialDateId;

    /** 所属机构ID */
    private Long orgId;

    /** 日期 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate specialDate;

    /** 日期名称 */
    private String dateName;

    /** 类型：WORKDAY工作日，REST休息日 */
    private String dateType;

    /** 备注 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;

    /** 状态：1启用，0停用 */
    private Integer status;
}

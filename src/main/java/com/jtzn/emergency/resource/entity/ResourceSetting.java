package com.jtzn.emergency.resource.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * 应急资源统一配置。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_setting")
public class ResourceSetting extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long settingId;
    private Long orgId;
    private Integer certWarnDays;
    private String checkCycle;
    private LocalDate lastCheckDate;
}

package com.jtzn.emergency.visualization.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 可视化区域坐标：一张图上区域的中心点，org_id 为 0 表示全省通用。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_visual_region")
public class VisualRegion extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long regionId;
    private Long orgId;
    private String regionName;
    private String road;
    private String cityName;
    private BigDecimal lng;
    private BigDecimal lat;
    private Integer sortOrder;
}

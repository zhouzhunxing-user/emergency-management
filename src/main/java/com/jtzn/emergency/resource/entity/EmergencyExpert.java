package com.jtzn.emergency.resource.entity;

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
 * 应急专家
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_expert")
public class EmergencyExpert extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long expertId;
    private Long orgId;
    /** 挂载仓库ID：资源总览地图的唯一空间坐标锚点 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long warehouseId;
    private String expertName;
    private String unit;
    private String birthMonth;
    private String gender;
    private String title;
    private String post;
    private String phone;
    private String address;
    private String field;
    private String specialties;
    private String auditStatus;
    private String auditRemark;
    private String dataSource;
    /** 挂载仓库名称（列表回填，非物理列） */
    @TableField(exist = false)
    private String warehouseName;
}

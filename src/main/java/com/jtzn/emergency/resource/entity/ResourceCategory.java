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
 * 应急物资分类
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_category")
public class ResourceCategory extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long categoryId;
    private Long orgId;
    private String categoryName;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String unitHint;
    /** 是否技术保障分类：1是，0否 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer techSupport;
    private Integer sortOrder;
    private Integer status;
}

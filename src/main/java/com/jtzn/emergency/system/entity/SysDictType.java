package com.jtzn.emergency.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 系统字典类型实体。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("sys_dict_type")
public class SysDictType extends BaseEntity {

    /** 字典类型ID */
    @TableId(type = IdType.AUTO)
    private Long dictTypeId;

    /** 字典类型 */
    private String dictType;

    /** 字典名称 */
    private String dictName;

    /** 状态：1启用，0停用 */
    private Integer status;
}

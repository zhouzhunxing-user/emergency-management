package com.jtzn.emergency.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 系统字典数据实体：org_id = 0 为平台公共模板项，org_id > 0 为机构覆盖/自定义项。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("sys_dict_data")
public class SysDictData extends BaseEntity {

    /** 字典数据ID */
    @TableId(type = IdType.AUTO)
    private Long dictDataId;

    /** 机构ID：0=平台公共默认项，>0=机构自定义或覆盖项 */
    private Long orgId;

    /** 字典类型 */
    private String dictType;

    /** 字典标签 */
    private String dictLabel;

    /** 字典值 */
    private String dictValue;

    /** 排序 */
    private Integer sortOrder;

    /** 状态：1启用，0停用 */
    private Integer status;

    /** 数据来源：SYSTEM 平台默认 / OVERRIDE 已本级覆盖 / CUSTOM 本级新增，非数据库字段 */
    @TableField(exist = false)
    private String sourceType;
}

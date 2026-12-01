package com.jtzn.emergency.system.pojo.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 字典数据新增/编辑参数。
 */
@Data
public class SysDictDataRequest {

    /** 字典数据ID，编辑时必填 */
    private Long dictDataId;

    /** 字典类型 */
    @NotBlank(message = "字典类型不能为空")
    private String dictType;

    /** 字典标签 */
    @NotBlank(message = "字典标签不能为空")
    private String dictLabel;

    /** 字典值 */
    @NotBlank(message = "字典值不能为空")
    private String dictValue;

    /** 排序 */
    private Integer sortOrder;

    /** 状态：1启用，0停用 */
    private Integer status;
}

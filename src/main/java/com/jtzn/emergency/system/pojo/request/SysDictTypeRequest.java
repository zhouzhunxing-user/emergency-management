package com.jtzn.emergency.system.pojo.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 字典类型新增/编辑参数。
 */
@Data
public class SysDictTypeRequest {

    /** 字典类型ID，编辑时必填 */
    private Long dictTypeId;

    /** 字典类型 */
    @NotBlank(message = "字典类型不能为空")
    private String dictType;

    /** 字典名称 */
    @NotBlank(message = "字典名称不能为空")
    private String dictName;

    /** 状态：1启用，0停用 */
    private Integer status;
}

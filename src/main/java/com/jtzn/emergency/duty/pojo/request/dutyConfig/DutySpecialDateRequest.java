package com.jtzn.emergency.duty.pojo.request.dutyConfig;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

/**
 * 特殊日期新增/编辑参数。
 */
@Data
public class DutySpecialDateRequest {

    /** 特殊日期ID，编辑时必填 */
    private Long specialDateId;

    /** 日期 */
    @NotNull(message = "日期不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate specialDate;

    /** 日期名称 */
    @NotBlank(message = "日期名称不能为空")
    @Size(max = 100, message = "日期名称不能超过100个字符")
    private String dateName;

    /** 类型：WORKDAY工作日，REST休息日 */
    @NotBlank(message = "日期类型不能为空")
    @Pattern(regexp = "WORKDAY|REST", message = "日期类型只能是工作日或休息日")
    private String dateType;

    /** 备注 */
    @Size(max = 500, message = "备注不能超过500个字符")
    private String remark;

    /** 状态：1启用，0停用 */
    private Integer status;
}

package com.jtzn.emergency.duty.pojo.request.dutyConfig;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalTime;

/**
 * 班次新增/编辑参数。
 */
@Data
public class DutyShiftRequest {

    /** 班次ID，编辑时必填 */
    private Long shiftId;

    /** 班次名称 */
    @NotBlank(message = "班次名称不能为空")
    @Size(max = 100, message = "班次名称不能超过100个字符")
    private String shiftName;

    /** 开始时间 */
    @NotNull(message = "开始时间不能为空")
    @JsonFormat(pattern = "HH:mm:ss")
    private LocalTime startTime;

    /** 结束时间 */
    @NotNull(message = "结束时间不能为空")
    @JsonFormat(pattern = "HH:mm:ss")
    private LocalTime endTime;

    /** 是否跨天：1是，0否 */
    @NotNull(message = "是否跨天不能为空")
    private Integer crossDay;

    /** 排序 */
    private Integer sortOrder;

    /** 状态：1启用，0停用 */
    private Integer status;

    /** 备注 */
    @Size(max = 500, message = "备注不能超过500个字符")
    private String remark;
}

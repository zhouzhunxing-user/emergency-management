package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 信息记录处理参数
 */
@Data
public class DutyRecordProcessRequest {

    /** 记录ID */
    @NotNull(message = "记录ID不能为空")
    private Long recordId;

    /** 处理结果 */
    @NotBlank(message = "处理结果不能为空")
    private String processResult;

    /** 后续要求 */
    private String processFollowUp;

    /** 是否直接办结 */
    private Boolean complete = false;
}

package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/** 台账办结复核参数 */
@Data
public class DutyRecordReviewRequest {
    /** 台账记录ID */
    @NotNull(message = "记录ID不能为空")
    private Long recordId;

    /** 是否通过 */
    @NotNull(message = "请选择复核结果")
    private Boolean approved;

    /** 复核意见 */
    @Size(max = 1000, message = "复核意见不能超过1000字")
    private String comment;

    /** 退回整改期限 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime correctionDeadline;
}



package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 信息记录重点关注参数
 */
@Data
public class DutyRecordFocusRequest {

    /** 记录ID */
    @NotNull(message = "记录ID不能为空")
    private Long recordId;

    /** 是否重点关注 */
    @NotNull(message = "关注状态不能为空")
    private Boolean focusFlag;
}

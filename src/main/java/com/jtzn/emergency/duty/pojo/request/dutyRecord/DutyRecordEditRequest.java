package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 信息记录编辑参数
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class DutyRecordEditRequest extends DutyRecordAddRequest {

    /** 主键ID */
    @NotNull(message = "主键ID不能为空")
    private Long recordId;
}

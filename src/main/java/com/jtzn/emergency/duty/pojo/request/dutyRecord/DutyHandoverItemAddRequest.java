package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 交班补充手工事项参数。
 */
@Data
public class DutyHandoverItemAddRequest {

    /** 事项标题 */
    @NotBlank(message = "请填写事项标题")
    private String recordTitle;

    /** 交接说明 */
    private String remark;

    /** 是否重点关注 */
    private Boolean focusFlag;
}

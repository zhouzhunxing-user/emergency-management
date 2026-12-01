package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 通信来电登记参数
 */
@Data
public class DutyCallRegisterRequest {

    /** 通话摘要或受理内容 */
    @NotBlank(message = "请填写通话摘要或受理内容")
    @Size(max = 500)
    private String callSummary;

    /** 来电业务分类，既有调用未传时归为其他。 */
    @Pattern(regexp = "CONSULTATION|COMPLAINT|ALERT|COORDINATION|FAX|OTHER")
    private String eventCategory;

    /** 转派责任人ID */
    private Long assigneeId;

    /** 是否重点关注 */
    private Boolean focusFlag;
}

package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 交接签字参数。
 */
@Data
public class DutyHandoverConfirmRequest {

    /** 签字密码（已登录会话默认免密确认，传入时校验） */
    @Size(max = 128, message = "签字密码过长")
    private String signPassword;

    /** 接班确认时的补充反馈。 */
    @Size(max = 500, message = "接班反馈不能超过500字")
    private String opinion;

    /** 已逐项核对的交接项 */
    private List<Long> checkedItemIds;
}

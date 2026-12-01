package com.jtzn.emergency.duty.pojo.request.dutyAssurance;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 保障任务办理动作请求。
 */
@Data
public class DutyAssuranceActionRequest {

    /** 动作 START/PROGRESS/RESOLVE/ACCEPT/RETURN/CANCEL */
    @NotBlank(message = "请选择操作")
    private String action;

    /** 进度百分比 */
    private Integer progress;

    /** 说明或意见 */
    @Size(max = 1000, message = "说明不能超过1000字")
    private String remark;
}

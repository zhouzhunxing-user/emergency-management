package com.jtzn.emergency.duty.pojo.request.dutyAssurance;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 保障任务分配请求。
 */
@Data
public class DutyAssuranceAssignRequest {

    /** 承办人 */
    @NotNull(message = "请选择承办人")
    private Long ownerId;

    /** 分配说明 */
    @Size(max = 500, message = "分配说明不能超过500字")
    private String remark;
}

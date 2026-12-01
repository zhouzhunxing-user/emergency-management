package com.jtzn.emergency.system.pojo.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 用户状态参数。
 */
@Data
public class UserStatusRequest {

    /** 状态：1启用，0停用 */
    @NotNull(message = "状态不能为空")
    private Integer status;
}

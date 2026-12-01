package com.jtzn.emergency.system.pojo.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 重置密码参数。
 */
@Data
public class ResetPasswordRequest {

    /** 新密码 */
    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 64, message = "密码长度必须为6-64个字符")
    private String password;
}

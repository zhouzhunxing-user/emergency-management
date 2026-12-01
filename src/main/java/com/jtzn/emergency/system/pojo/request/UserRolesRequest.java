package com.jtzn.emergency.system.pojo.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 用户角色分配参数。
 */
@Data
public class UserRolesRequest {

    /** 角色ID列表 */
    @NotNull(message = "角色ID列表不能为空")
    private List<Long> roleIds;
}

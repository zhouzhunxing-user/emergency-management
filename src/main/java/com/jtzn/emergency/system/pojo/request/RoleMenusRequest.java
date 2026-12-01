package com.jtzn.emergency.system.pojo.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 角色菜单分配参数。
 */
@Data
public class RoleMenusRequest {

    /** 菜单ID列表 */
    @NotNull(message = "菜单ID列表不能为空")
    private List<Long> menuIds;
}

package com.jtzn.emergency.system.pojo.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 切换机构参数。
 */
@Data
public class SwitchOrgRequest {

    /** 目标机构ID */
    @NotNull(message = "机构ID不能为空")
    private Long orgId;

    /** 是否包含下级；为空时按目标机构是否有下级决定 */
    private Boolean includeChildren;
}

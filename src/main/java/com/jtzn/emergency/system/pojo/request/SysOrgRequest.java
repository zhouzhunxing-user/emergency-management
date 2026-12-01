package com.jtzn.emergency.system.pojo.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 机构新增/编辑参数。
 */
@Data
public class SysOrgRequest {

    /** 机构ID，编辑时必填 */
    private Long orgId;

    /** 上级机构ID，顶级为0 */
    @NotNull(message = "上级机构不能为空")
    private Long parentId;

    /** 机构物化路径，由服务端维护 */
    @Size(max = 500, message = "机构物化路径不能超过500个字符")
    private String orgPath;

    /** 机构名称 */
    @NotBlank(message = "机构名称不能为空")
    @Size(max = 100, message = "机构名称不能超过100个字符")
    private String orgName;

    /** 机构层级 */
    private Integer orgLevel;

    /** 排序 */
    private Integer sortOrder;

    /** 状态：1启用，0停用 */
    private Integer status;
}

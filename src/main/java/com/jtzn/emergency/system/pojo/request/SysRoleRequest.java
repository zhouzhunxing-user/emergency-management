package com.jtzn.emergency.system.pojo.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 角色新增/编辑参数。
 */
@Data
public class SysRoleRequest {

    /** 角色ID，编辑时必填 */
    private Long roleId;

    /** 所属机构ID */
    @NotNull(message = "所属机构不能为空")
    private Long orgId;

    /** 角色编码 */
    @NotBlank(message = "角色编码不能为空")
    @Size(max = 50, message = "角色编码不能超过50个字符")
    private String roleCode;

    /** 角色名称 */
    @NotBlank(message = "角色名称不能为空")
    @Size(max = 50, message = "角色名称不能超过50个字符")
    private String roleName;

    /** 数据范围：1全部，2本单位，3本单位及下级，4仅本人 */
    @NotNull(message = "数据范围不能为空")
    private Integer dataScope;

    /** 状态：1启用，0停用 */
    private Integer status;

    /** 备注 */
    @Size(max = 500, message = "备注不能超过500个字符")
    private String remark;
}

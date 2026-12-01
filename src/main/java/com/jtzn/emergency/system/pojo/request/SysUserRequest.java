package com.jtzn.emergency.system.pojo.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 用户新增/编辑参数。
 */
@Data
public class SysUserRequest {

    /** 用户ID，编辑时必填 */
    private Long userId;

    /** 用户名 */
    @NotBlank(message = "用户名不能为空")
    @Size(max = 50, message = "用户名不能超过50个字符")
    private String username;

    /** 外部工号 */
    @Size(max = 100, message = "外部工号不能超过100个字符")
    private String externalEmployeeNo;

    /** 密码，新增必填，编辑为空表示不修改 */
    @Size(max = 64, message = "密码不能超过64个字符")
    private String password;

    /** 昵称 */
    @NotBlank(message = "昵称不能为空")
    @Size(max = 50, message = "昵称不能超过50个字符")
    private String nickName;

    /** 所属机构ID */
    @NotNull(message = "所属机构不能为空")
    private Long orgId;

    /** 所属部门ID，可选且必须属于同一机构 */
    private Long deptId;

    /** 手机号 */
    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    @Size(max = 20, message = "手机号不能超过20个字符")
    private String phone;

    /** 状态：1启用，0停用 */
    private Integer status;

    /** 角色ID列表 */
    @NotNull(message = "角色ID列表不能为空")
    private List<Long> roleIds;
}

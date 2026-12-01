package com.jtzn.emergency.system.pojo.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 部门新增/编辑参数。
 */
@Data
public class SysDeptRequest {

    /** 部门ID，编辑时必填 */
    private Long deptId;

    /** 所属机构ID */
    @NotNull(message = "所属机构不能为空")
    private Long orgId;

    /** 上级部门ID，顶级为0 */
    @NotNull(message = "上级部门不能为空")
    private Long parentId;

    /** 部门名称 */
    @NotBlank(message = "部门名称不能为空")
    @Size(max = 100, message = "部门名称不能超过100个字符")
    private String deptName;

    /** 负责人用户ID */
    private Long leaderId;

    /** 排序 */
    private Integer sortOrder;

    /** 状态：1启用，0停用 */
    private Integer status;
}

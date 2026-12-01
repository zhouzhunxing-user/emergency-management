package com.jtzn.emergency.system.pojo.response;

import lombok.Data;

/**
 * 部门选项。
 */
@Data
public class DeptOption {
    private Long deptId;
    private String deptName;
    private Long parentId;
}

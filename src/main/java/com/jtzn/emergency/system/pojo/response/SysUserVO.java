package com.jtzn.emergency.system.pojo.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户列表响应，不包含密码。
 */
@Data
public class SysUserVO {

    /** 用户ID */
    private Long userId;

    /** 用户名 */
    private String username;

    /** 外部工号 */
    private String externalEmployeeNo;

    /** 昵称 */
    private String nickName;

    /** 所属机构ID */
    private Long orgId;

    /** 机构名称 */
    private String orgName;

    /** 所属部门ID */
    private Long deptId;

    /** 部门名称 */
    private String deptName;

    /** 手机号 */
    private String phone;

    /** 状态 */
    private Integer status;

    /** 角色ID列表 */
    private List<Long> roleIds;

    /** 角色名称列表 */
    private List<String> roleNames;

    /** 创建时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;

    /** 更新时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime updateTime;
}

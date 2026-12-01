package com.jtzn.emergency.duty.pojo.request.dutySchedule;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 班组新增/编辑参数。
 */
@Data
public class DutyGroupRequest {

    /** 班组ID，编辑时必填 */
    private Long groupId;

    /** 班组名称 */
    @NotBlank(message = "班组名称不能为空")
    @Size(max = 100, message = "班组名称不能超过100个字符")
    private String groupName;

    /** 组长用户ID */
    private Long leaderId;

    /** 组员用户ID列表 */
    private List<Long> memberIds;

    /** 排序 */
    private Integer sortOrder;

    /** 状态：1启用，0停用 */
    private Integer status;

    /** 备注 */
    @Size(max = 500, message = "备注不能超过500个字符")
    private String remark;
}

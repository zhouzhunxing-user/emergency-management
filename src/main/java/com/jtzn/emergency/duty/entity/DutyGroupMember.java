package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 班组成员。
 */
@Data
@NoArgsConstructor
@TableName("emg_duty_group_member")
public class DutyGroupMember {

    /** 班组ID */
    private Long groupId;

    /** 用户ID */
    private Long userId;

    /** 组内排序 */
    private Integer sortOrder;
}

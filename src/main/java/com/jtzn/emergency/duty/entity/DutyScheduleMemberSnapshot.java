package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 排班人员快照：发布或调班时固化班组名称、组长与成员。
 */
@Data
@NoArgsConstructor
@TableName("emg_duty_schedule_member_snapshot")
public class DutyScheduleMemberSnapshot {

    /** 快照ID */
    @TableId(type = IdType.AUTO)
    private Long snapshotId;

    /** 排班ID */
    private Long scheduleId;

    /** 所属机构ID */
    private Long orgId;

    /** 班组ID */
    private Long groupId;

    /** 发布时班组名称 */
    private String groupName;

    /** 用户ID */
    private Long userId;

    /** 发布时姓名 */
    private String nickName;

    /** 是否组长：1是，0否 */
    private Integer isLeader;

    /** 组内排序 */
    private Integer sortOrder;

    /** 创建时间 */
    private LocalDateTime createTime;
}

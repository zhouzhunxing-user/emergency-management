package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 交接班交接项，保留交接时快照。
 */
@TableName("emg_duty_handover_item")
@Data
@NoArgsConstructor
public class DutyHandoverItem {

    /** 交接项ID */
    @TableId(type = IdType.AUTO)
    private Long itemId;

    /** 交接单ID */
    private Long handoverId;

    /** 台账记录ID，手工补充为空 */
    private Long recordId;

    /** 来源对象ID：待办巡查任务进交接单时为巡查任务ID，其余为空 */
    private Long sourceRefId;

    /** UNCLOSED/FOCUS/MANUAL */
    private String itemGroup;

    /** 是否手工补充 */
    private Boolean manualFlag;

    /** 事项编号快照 */
    private String recordNo;

    /** 事项标题快照 */
    private String recordTitle;

    /** 事项状态快照 */
    private String recordStatus;

    /** 来源快照 */
    private String source;

    /** 记录人快照 */
    private String ownerName;

    /** 责任人快照 */
    private String assigneeName;

    /** 重点关注快照 */
    private Boolean focusFlag;

    /** 交接说明 */
    private String remark;

    /** 是否已核对 */
    private Boolean checkedFlag;

    /** 接班指派给 */
    private Long assignedToId;

    /** 接班指派人姓名 */
    private String assignedToName;

    /** 指派时间 */
    private LocalDateTime assignedAt;

    /** 排序 */
    private Integer sortOrder;

    /** 创建时间 */
    private LocalDateTime createTime;
}

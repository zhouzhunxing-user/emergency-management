package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 信息记录响应
 */
@Data
public class DutyRecordVO {

    /** 主键ID */
    private Long recordId;

    /** 事项编号 */
    private String recordNo;

    /** 记录标题 */
    private String recordTitle;

    /** 记录类型 */
    private String recordType;

    /** 关联事件ID */
    private Long eventId;

    /** 关联事件编号 */
    private String eventNo;

    /** 记录内容 */
    private String recordContent;

    /** 来源：SYSTEM/VOICE/CUSTOMER/PATROL/MANUAL */
    private String source;

    /** 来源编号 */
    private String sourceNo;

    /** 来源摘要 */
    private String sourceSummary;

    /** 来源业务ID */
    private Long sourceRefId;

    /** 归属当班值班员ID */
    private Long ownerId;

    /** 记录人姓名快照 */
    private String ownerName;

    /** 责任人ID */
    private Long assigneeId;

    /** 责任人姓名快照 */
    private String assigneeName;

    /** 所属机构ID */
    private Long orgId;

    /** 班次ID */
    private Long shiftId;

    /** 所属班次日期 */
    private LocalDate shiftDate;

    /** 班次名称快照 */
    private String shiftName;

    /** 记录状态 */
    private String recordStatus;

    /** 是否重点关注 */
    private Boolean focusFlag;

    /** 发生时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime happenTime;

    /** 发生地点 */
    private String location;

    /** 涉及单位 */
    private String involvedUnit;

    /** 联系人 */
    private String contactName;

    /** 联系电话 */
    private String contactPhone;

    /** 类型扩展字段 */
    private Map<String, String> extraFields;

    /** 备注 */
    private String remark;

    /** 处理结果 */
    private String processResult;

    /** 后续要求 */
    private String processFollowUp;

    /** 办结时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime completedAt;

    /** 复核状态 */
    private String reviewStatus;

    /** 最近一次复核意见 */
    private String reviewComment;

    /** 最近一次复核人ID */
    private Long reviewerId;

    /** 最近一次提交复核的处理人ID */
    private Long lastSubmitterId;

    /** 最近一次复核时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime reviewedAt;

    /** 整改期限 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime correctionDeadline;

    /** 归档时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime archivedAt;

    /** 附件 */
    private List<DutyRecordAttachmentVO> attachments;

    /** 处理时间线 */
    private List<DutyRecordLogVO> timeline;

    /** 当前登录用户是否可操作该记录（编辑/转派/删除/处理） */
    private Boolean operable;

    /** 创建时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;

    /** 更新时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime updateTime;
}

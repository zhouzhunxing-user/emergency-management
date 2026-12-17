package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 通信受理、日常巡查登记时同步生成台账记录的命令。
 */
@Data
public class DutyRecordSourceCommand {

    /** 记录类型 */
    private String recordType;

    /** 记录标题 */
    private String recordTitle;

    /** 记录内容 */
    private String recordContent;

    /** 来源：VOICE/CUSTOMER/PATROL */
    private String source;

    /** 来源编号 */
    private String sourceNo;

    /** 来源摘要 */
    private String sourceSummary;

    /** 来源业务ID */
    private Long sourceRefId;

    /** 发生时间 */
    private LocalDateTime happenTime;

    /** 发生地点 */
    private String location;

    /** 涉及单位 */
    private String involvedUnit;

    /** 联系人 */
    private String contactName;

    /** 联系电话 */
    private String contactPhone;

    /** 责任人ID */
    private Long assigneeId;

    /** 初次整改期限 */
    private LocalDateTime correctionDeadline;

    /** 是否重点关注 */
    private Boolean focusFlag;

    /** 类型扩展字段 */
    private Map<String, String> extraFields;

    /** 是否同步直接办结（免复核，仅非重点关注、非巡查整改的普通记录可用） */
    private Boolean directClose;
}

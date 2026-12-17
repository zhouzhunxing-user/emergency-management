package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 信息记录新增参数，来源固定为手工登记。
 */
@Data
public class DutyRecordAddRequest {

    /** 记录标题 */
    @NotBlank(message = "记录标题不能为空")
    private String recordTitle;

    /** 记录类型 */
    @NotBlank(message = "记录类型不能为空")
    private String recordType;

    /** 记录内容 */
    private String recordContent;

    /** 责任人ID */
    private Long assigneeId;

    /** 班次ID，为空时按发生时间自动匹配 */
    private Long shiftId;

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

    /** 是否重点关注 */
    private Boolean focusFlag;

    /** 类型扩展字段 */
    private Map<String, String> extraFields;

    /** 已上传附件ID */
    private List<Long> attachmentIds;

    /** 备注 */
    private String remark;

    /** 是否当场直接办结（免复核，仅非重点关注普通记录可用） */
    private Boolean directClose;
}

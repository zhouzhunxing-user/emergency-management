package com.jtzn.emergency.visualization.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.attachment.pojo.AttachmentVO;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 报告：评估报告、再现报告与统计报表共用。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_report")
public class Report extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long reportId;
    private String reportNo;
    private Long orgId;
    private String reportType;
    private String title;
    private String period;
    private String relatedType;
    private Long relatedId;
    /** DRAFT/CONFIRMED/ARCHIVED */
    private String status;
    private String summary;
    private String contentJson;
    private String dataStatusJson;
    /** GENERATED/UPLOADED */
    private String source;
    private Long authorId;
    private String authorName;
    private Long confirmedBy;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime confirmedAt;
    private String confirmNote;
    private Long archivedBy;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime archivedAt;
    private Integer versionNo;
    private Long fileAttachmentId;

    @TableField(exist = false)
    private List<ReportVersion> versions;

    @TableField(exist = false)
    private String orgName;

    /** 关联对象中文说明，如「EV-20260115-001 · 京石高速追尾事故」 */
    @TableField(exist = false)
    private String relatedLabel;

    @TableField(exist = false)
    private List<AttachmentVO> attachments;

    /** 打印视图使用，仅展示 */
    @TableField(exist = false)
    private String printedAt;
}

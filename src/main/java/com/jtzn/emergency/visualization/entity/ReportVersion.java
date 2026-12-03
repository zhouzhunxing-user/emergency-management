package com.jtzn.emergency.visualization.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 报告版本：每次编辑草稿保存一个版本。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_report_version")
public class ReportVersion extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long versionId;
    private Long reportId;
    private Integer versionNo;
    private String title;
    private String summary;
    private String contentJson;
    private String changeNote;
    private Long editorId;
    private String editorName;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime editedAt;
}

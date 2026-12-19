package com.jtzn.emergency.resource.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 应急知识文献
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_knowledge_doc")
public class KnowledgeDoc extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long docId;
    private Long orgId;
    private String title;
    private String category;
    private String tags;
    private String version;
    private String ownerName;
    private String docStatus;
    private Integer shared;
    private String summary;
    private String content;
    private String dataSource;
    private Integer downloads;
    private String reviewer;
    private String reviewNote;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime publishTime;
    /** 仅请求参数：具备审核权限的人员保存时是否直接发布 */
    @TableField(exist = false)
    private Boolean publishNow;
}

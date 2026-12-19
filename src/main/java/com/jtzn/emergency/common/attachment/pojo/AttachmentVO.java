package com.jtzn.emergency.common.attachment.pojo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 统一附件展示对象。
 */
@Data
public class AttachmentVO {

    /** 主键ID */
    private Long attachmentId;

    /** 业务类型 */
    private String bizType;

    /** 业务对象ID */
    private Long bizId;

    /** 原始文件名 */
    private String fileName;

    /** 文件大小（字节） */
    private Long fileSize;

    /** 内容类型 */
    private String contentType;

    /** 附件分类 */
    private String category;

    /** 上传人ID */
    private Long uploadUserId;

    /** 上传人姓名 */
    private String uploadUserName;

    /** 上传时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;
}

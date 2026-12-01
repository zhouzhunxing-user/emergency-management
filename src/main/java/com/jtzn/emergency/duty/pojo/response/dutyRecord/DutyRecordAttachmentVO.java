package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import lombok.Data;

/**
 * 信息记录附件响应
 */
@Data
public class DutyRecordAttachmentVO {

    /** 附件ID */
    private Long attachmentId;

    /** 原始文件名 */
    private String fileName;

    /** 文件字节数 */
    private Long fileSize;

    /** 文件类型 */
    private String contentType;
}

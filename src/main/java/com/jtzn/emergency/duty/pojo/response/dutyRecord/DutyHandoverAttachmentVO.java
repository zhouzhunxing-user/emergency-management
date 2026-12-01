package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import lombok.Data;

/**
 * 交接班附件响应。
 */
@Data
public class DutyHandoverAttachmentVO {

    private Long attachmentId;

    private String fileName;

    private Long fileSize;

    private String contentType;
}

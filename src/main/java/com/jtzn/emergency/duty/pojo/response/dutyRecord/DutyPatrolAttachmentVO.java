package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 巡查任务巡查截图/佐证图片附件响应
 */
@Data
public class DutyPatrolAttachmentVO {

    /** 附件ID */
    private Long attachmentId;

    /** 巡查任务ID */
    private Long taskId;

    /** 原始文件名 */
    private String fileName;

    /** 文件大小（字节） */
    private Long fileSize;

    /** 文件类型 */
    private String contentType;

    /** 上传人姓名 */
    private String uploaderName;

    /** 上传时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;
}

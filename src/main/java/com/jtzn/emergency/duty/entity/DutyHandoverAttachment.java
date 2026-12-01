package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 交接班附件。
 */
@TableName("emg_duty_handover_attachment")
@Data
@NoArgsConstructor
public class DutyHandoverAttachment {

    /** 附件ID */
    @TableId(type = IdType.AUTO)
    private Long attachmentId;

    /** 交接单ID */
    private Long handoverId;

    /** 原始文件名 */
    private String fileName;

    /** 存储文件名 */
    private String storedName;

    /** 文件字节数 */
    private Long fileSize;

    /** 文件类型 */
    private String contentType;

    /** 上传人 */
    private Long uploadedBy;

    /** 上传时间 */
    private LocalDateTime createTime;
}

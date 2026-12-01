package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 信息记录附件，对应表 emg_duty_record_attachment
 */
@TableName("emg_duty_record_attachment")
@Data
@NoArgsConstructor
public class DutyRecordAttachment {

    /** 附件ID */
    @TableId(type = IdType.AUTO)
    private Long attachmentId;

    /** 事项ID，上传后绑定 */
    private Long recordId;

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

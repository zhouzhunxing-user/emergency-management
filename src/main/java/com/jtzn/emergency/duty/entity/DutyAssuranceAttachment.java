package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 保障任务附件。
 */
@TableName("emg_duty_assurance_attachment")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class DutyAssuranceAttachment extends BaseEntity {

    /** 附件ID */
    @TableId(type = IdType.AUTO)
    private Long attachmentId;

    /** 机构ID */
    private Long orgId;

    /** 任务ID */
    private Long taskId;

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
}

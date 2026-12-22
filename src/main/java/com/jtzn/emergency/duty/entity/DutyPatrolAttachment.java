package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 巡查任务巡查截图/佐证图片附件，对应表 emg_duty_patrol_attachment
 */
@TableName("emg_duty_patrol_attachment")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class DutyPatrolAttachment extends BaseEntity {

    /** 附件ID */
    @TableId(type = IdType.AUTO)
    private Long attachmentId;

    /** 所属机构ID */
    private Long orgId;

    /** 巡查任务ID */
    private Long taskId;

    /** 原始文件名 */
    private String fileName;

    /** 存储文件名 */
    private String storedName;

    /** 文件大小（字节） */
    private Long fileSize;

    /** 文件类型 */
    private String contentType;

    /** 上传人 */
    private Long uploadedBy;
}

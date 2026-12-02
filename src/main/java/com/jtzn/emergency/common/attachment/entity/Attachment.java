package com.jtzn.emergency.common.attachment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 统一附件：评估证据、过程再现、报告、事件处置结果、知识文献等共用。
 */
@TableName("emg_attachment")
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class Attachment extends BaseEntity {

    /** 主键ID */
    @TableId(type = IdType.AUTO)
    private Long attachmentId;

    /** 所属机构ID */
    private Long orgId;

    /** 业务类型 */
    private String bizType;

    /** 业务对象ID */
    private Long bizId;

    /** 原始文件名 */
    private String fileName;

    /** 存储文件名 */
    private String storedName;

    /** 相对存储路径 */
    private String filePath;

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
}

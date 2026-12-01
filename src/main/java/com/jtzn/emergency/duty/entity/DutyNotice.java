package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 站内通知投递记录，对应表 emg_duty_notice。
 */
@TableName("emg_duty_notice")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class DutyNotice extends BaseEntity {

    /** 通知ID */
    @TableId(type = IdType.AUTO)
    private Long noticeId;

    /** 所属机构ID */
    private Long orgId;

    /** 接收人ID */
    private Long receiverId;

    /** 场景编码 */
    private String sceneCode;

    /** INFO/WARN/DANGER */
    private String level;

    /** 标题 */
    private String title;

    /** 内容 */
    private String content;

    /** 关联业务类型 */
    private String bizType;

    /** 关联业务ID */
    private Long bizId;

    /** 前端跳转路径 */
    private String bizPath;

    /** 去重键：同一接收人同一事件只通知一次 */
    private String dedupKey;

    /** 是否已读：1是，0否 */
    private Integer readFlag;

    /** 阅读时间 */
    private LocalDateTime readAt;
}

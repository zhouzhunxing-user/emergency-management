package com.jtzn.emergency.common.notice;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 站内通知响应。
 */
@Data
public class NoticeVO {

    /** 通知ID */
    private Long noticeId;

    /** 场景编码 */
    private String sceneCode;

    /** 级别 INFO/WARN/DANGER */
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

    /** 是否已读 */
    private boolean read;

    /** 通知时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;
}

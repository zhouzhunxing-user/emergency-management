package com.jtzn.emergency.duty.pojo.response.dutyNotice;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 站内通知响应。
 */
@Data
public class DutyNoticeVO {

    private Long noticeId;

    private String sceneCode;

    /** INFO/WARN/DANGER */
    private String level;

    private String title;

    private String content;

    private String bizType;

    private Long bizId;

    private String bizPath;

    private boolean read;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;
}

package com.jtzn.emergency.integration.pojo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 外部接入状态行：能力、提供方、接入方式与当前真实状态。
 */
@Data
public class IntegrationCapabilityVO {

    /** 能力编码 */
    private String capability;

    /** 能力名称 */
    private String name;

    /** 提供方 */
    private String provider;

    /** 接入方式 */
    private String accessMode;

    /** 本系统使用位置 */
    private String usage;

    /** 模式 MOCK/LIVE/SELF */
    private String mode;

    /** 接入类型 SELF=本系统自建 / INBOUND=外部推送 / OUTBOUND=本系统调用 / NONE=未接入 */
    private String kind;

    /** 状态 LIVE/MOCK/MANUAL_IMPORT/NOT_CONNECTED */
    private String status;

    /** 状态中文说明 */
    private String statusText;

    /** 最近同步时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime lastSyncTime;

    /** 最近一次结果 */
    private String lastResult;

    /** 最近一次结果说明 */
    private String lastMessage;

    /** 是否支持手工导入 */
    private boolean importable;

    /** 手工导入格式 */
    private String importFormat;

    /** 当前状态的补充说明 */
    private String note;

    /** 是否允许生成演示数据（仅演示开关打开时的考勤能力） */
    private boolean demoEnabled;
}

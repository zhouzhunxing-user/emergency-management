package com.jtzn.emergency.duty.support;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * 通知投递参数：业务代码只描述“发生了什么事”，接收人由规则解析。
 */
@Data
@Builder
public class DutyNoticeMessage {

    /** 场景编码，对应通知规则 */
    private String sceneCode;

    /** 业务所属机构 */
    private Long orgId;

    /** 关联业务类型 */
    private String bizType;

    /** 关联业务ID */
    private Long bizId;

    /** 前端跳转路径 */
    private String bizPath;

    /** 标题 */
    private String title;

    /** 内容 */
    private String content;

    /** 去重键，同一接收人同一事件只通知一次 */
    private String dedupKey;

    /** 业务上下文必发接收人，如接班值班长 */
    private List<Long> receiverIds;

    /** 需要排除的操作人，避免自己通知自己 */
    private Long excludeUserId;

    /** 是否按规则的升级角色投递 */
    private boolean escalate;
}

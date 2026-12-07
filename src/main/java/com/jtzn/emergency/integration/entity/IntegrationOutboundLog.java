package com.jtzn.emergency.integration.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 外部能力出站调用日志：短信、调度推送、跨省共享等调用均记录实际结果。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_integration_outbound_log")
public class IntegrationOutboundLog extends BaseEntity {

    /** 主键ID */
    @TableId(type = IdType.AUTO)
    private Long logId;

    /** 归属机构ID（空表示平台级/调度线程） */
    private Long orgId;

    /** 能力编码 */
    private String capability;

    /** 业务类型 */
    private String bizType;

    /** 业务ID */
    private Long bizId;

    /** 接收方 */
    private String receivers;

    /** 发送内容摘要 */
    private String content;

    /** 结果 SIMULATED/SUCCESS/FAILED */
    private String result;

    /** 失败原因 */
    private String errorMsg;

    /** 调用时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createdAt;
}

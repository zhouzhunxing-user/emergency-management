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
 * 外部能力入站同步日志：每次外部推送记录一条批次结果。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_integration_sync_log")
public class IntegrationSyncLog extends BaseEntity {

    /** 主键ID */
    @TableId(type = IdType.AUTO)
    private Long logId;

    /** 归属机构ID（空表示平台级） */
    private Long orgId;

    /** 能力编码 */
    private String capability;

    /** 来源 PUSH=外部实时推送 / IMPORT=手工表格导入 */
    private String source;

    /** 外部批次号 */
    private String batchNo;

    /** 总条数 */
    private Integer totalCount;

    /** 成功条数 */
    private Integer successCount;

    /** 失败条数 */
    private Integer failCount;

    /** 结果 SUCCESS/PARTIAL/FAILED */
    private String status;

    /** 失败行号与原因 */
    private String errorMsg;

    /** 请求报文摘要 SHA-256 */
    private String payloadDigest;

    /** 接收时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime receivedAt;
}

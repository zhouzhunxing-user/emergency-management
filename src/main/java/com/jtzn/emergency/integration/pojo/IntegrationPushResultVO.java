package com.jtzn.emergency.integration.pojo;

import lombok.Data;

import java.util.List;

/**
 * 外部推送处理结果。
 */
@Data
public class IntegrationPushResultVO {

    /** 批次号 */
    private String batchNo;

    /** 总条数 */
    private int total;

    /** 成功条数 */
    private int success;

    /** 失败条数 */
    private int failed;

    /** 结果说明 */
    private String message;

    /** 失败明细，仅手工导入返回 */
    private List<ImportFailureVO> failures;
}

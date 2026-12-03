package com.jtzn.emergency.integration.pojo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 手工导入的失败行，供页面展示与下载失败明细。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ImportFailureVO {

    /** Excel 行号 */
    private Integer row;
    /** 外部记录编号或事件编号，可空 */
    private String externalNo;
    /** 失败原因 */
    private String reason;
}

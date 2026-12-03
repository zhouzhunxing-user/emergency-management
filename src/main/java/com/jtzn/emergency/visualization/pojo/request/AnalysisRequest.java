package com.jtzn.emergency.visualization.pojo.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 数据分析请求：分析周期、对比基准与分析维度。
 */
@Data
public class AnalysisRequest {

    /** 当期开始时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime currentFrom;

    /** 当期结束时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime currentTo;

    /** 基准期开始时间，可空；为空时取当期前一个同长度期间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime baselineFrom;

    /** 基准期结束时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime baselineTo;

    /** 分析维度：TYPE、REGION、LEVEL */
    private String dimension;
}

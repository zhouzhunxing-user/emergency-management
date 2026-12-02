package com.jtzn.emergency.integration.pojo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 入站处理结果：逐条统计成功与失败，失败明细写同步日志。
 */
@Data
public class IngestResult {

    /** 总条数 */
    private int total;

    /** 成功条数 */
    private int success;

    /** 失败明细，格式“第 n 条：原因” */
    private final List<String> errors = new ArrayList<>();

    /**
     * 构造结果。
     *
     * @param total 总条数
     */
    public IngestResult(int total) {
        this.total = total;
    }

    /**
     * 记一条成功。
     */
    public void markSuccess() {
        success++;
    }

    /**
     * 记一条失败。
     *
     * @param message 失败原因
     */
    public void markFail(String message) {
        errors.add(message);
    }

    /**
     * 失败条数。
     *
     * @return 失败条数
     */
    public int getFailed() {
        return Math.max(0, total - success);
    }

    /**
     * 批次结果。
     *
     * @return SUCCESS/PARTIAL/FAILED
     */
    public String status() {
        if (getFailed() == 0) {
            return "SUCCESS";
        }
        return success == 0 ? "FAILED" : "PARTIAL";
    }

    /**
     * 失败明细文本，供同步日志记录。
     *
     * @return 失败明细
     */
    public String errorMessage() {
        if (errors.isEmpty()) {
            return null;
        }
        String text = String.join("; ", errors);
        return text.length() > 1000 ? text.substring(0, 1000) : text;
    }
}

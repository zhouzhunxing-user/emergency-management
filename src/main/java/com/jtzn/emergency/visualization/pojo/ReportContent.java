package com.jtzn.emergency.visualization.pojo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 报告正文：结论、主要问题、工作建议与表格。
 * <p>
 * 与 ReportDraftBuilder 生成的 content_json 结构一致，结论字段兼容字符串与数组两种历史写法。
 */
@Data
public class ReportContent {

    /** 评估结论，按条目保存；兼容存量单字符串 JSON（旧版导出正文空白根因） */
    @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
    private List<String> conclusion = new ArrayList<>();
    /** 主要问题 */
    private List<String> problems = new ArrayList<>();
    /** 工作建议 */
    private List<String> suggestions = new ArrayList<>();
    /** 只读表格 */
    private List<Table> tables = new ArrayList<>();

    /** 表格 */
    @Data
    public static class Table {
        private String title;
        private List<String> headers = new ArrayList<>();
        private List<List<String>> rows = new ArrayList<>();
    }
}

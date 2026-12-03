package com.jtzn.emergency.visualization.pojo.response;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 统计报表预览：标题、期间、表头、数据行与合计行。
 */
@Data
public class StatReportPreviewVO {

    private String title;
    private String period;
    private List<String> headers = new ArrayList<>();
    private List<List<String>> rows = new ArrayList<>();
    private List<String> totalRow = new ArrayList<>();
    private String orgName;
    private String compiledAt;
}

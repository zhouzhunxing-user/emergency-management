package com.jtzn.emergency.visualization.pojo.request;

import com.jtzn.emergency.visualization.pojo.ReportContent;
import lombok.Data;

/**
 * 保存报告编辑内容。
 */
@Data
public class ReportEditRequest {

    /** 标题 */
    private String title;
    /** 摘要 */
    private String summary;
    /** 正文 */
    private ReportContent content;
    /** 修改说明 */
    private String changeNote;
}

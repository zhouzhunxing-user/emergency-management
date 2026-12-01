package com.jtzn.emergency.dashboard.pojo.response;

import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordVO;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 工作台汇总响应。
 */
@Data
public class DashboardSummaryVO {

    /** 当前机构名称 */
    private String orgName;

    /** 记录总数 */
    private Long recordTotal;

    /** 未办结总数 */
    private Long unclosedTotal;

    /** 我的记录总数 */
    private Long myTotal;

    /** 今日新增总数 */
    private Long todayTotal;

    /** 最近记录，最多5条 */
    private List<DutyRecordVO> recentRecords = new ArrayList<>();
}

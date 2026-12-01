package com.jtzn.emergency.dashboard.service;

import com.jtzn.emergency.dashboard.pojo.response.DashboardSummaryVO;
import com.jtzn.emergency.dashboard.pojo.response.WorkbenchVO;

/**
 * 工作台服务。
 */
public interface DashboardService {

    /** 工作台汇总 */
    DashboardSummaryVO summary();

    /** 值守工作台：当前班次、待办、事项与通知 */
    WorkbenchVO workbench();
}

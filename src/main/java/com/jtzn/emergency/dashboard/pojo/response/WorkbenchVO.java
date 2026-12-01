package com.jtzn.emergency.dashboard.pojo.response;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 值守工作台响应：当前班次、待办、事项与通知。
 */
@Data
public class WorkbenchVO {

    /** 当前机构名称 */
    private String orgName;

    /** 业务日期，yyyy-MM-dd */
    private String date;

    /** 星期，如 星期二 */
    private String weekday;

    /** 当前角色描述 */
    private String roleLabel;

    /** 当前班次，未发布或未匹配时为 null */
    private ShiftVO shift;

    /** 班次不可用原因 */
    private String shiftHint;

    /** 顶部指标 */
    private List<MetricVO> metrics = new ArrayList<>();

    /** 我的待办 */
    private List<TodoVO> todos = new ArrayList<>();

    /** 我的未闭环事项 */
    private List<RecordItemVO> myItems = new ArrayList<>();

    /** 全范围未闭环事项 */
    private List<RecordItemVO> unclosedItems = new ArrayList<>();

    /** 通知 */
    private List<NoticeVO> notices = new ArrayList<>();

    /** 站内通知未读数 */
    private Long unreadTotal;

    /** 本月排班概况 */
    private MonthPlanVO monthPlan;

    /** 当前班次信息 */
    @Data
    public static class ShiftVO {
        /** 班次名称 */
        private String name;
        /** 班组名称 */
        private String groupName;
        /** 值班长姓名 */
        private String leaderName;
        /** 开始时刻，HH:mm */
        private String start;
        /** 结束时刻，HH:mm */
        private String end;
        /** 已运行时长描述 */
        private String elapsedText;
        /** 距交接时长描述 */
        private String remainText;
        /** 班次进度百分比 */
        private int progress;
        /** 在岗人员 */
        private List<StaffVO> staff = new ArrayList<>();
    }

    /** 在岗人员 */
    @Data
    public static class StaffVO {
        /** 姓名 */
        private String name;
        /** 岗位 */
        private String role;
    }

    /** 指标 */
    @Data
    public static class MetricVO {
        /** 指标名称 */
        private String label;
        /** 数值 */
        private long value;
        /** 单位 */
        private String unit;
        /** 语气：normal/warn/danger */
        private String tone;
    }

    /** 待办 */
    @Data
    public static class TodoVO {
        /** 类型键 */
        private String key;
        /** 标题 */
        private String title;
        /** 说明 */
        private String sub;
        /** 待办数量 */
        private long count;
        /** 跳转路径 */
        private String path;
    }

    /** 事项条目 */
    @Data
    public static class RecordItemVO {
        /** 事项ID */
        private Long recordId;
        /** 事项编号 */
        private String recordNo;
        /** 标题 */
        private String title;
        /** 类型编码 */
        private String type;
        /** 类型名称 */
        private String typeLabel;
        /** 来源编码 */
        private String source;
        /** 来源名称 */
        private String sourceLabel;
        /** 状态编码 */
        private String status;
        /** 状态名称 */
        private String statusLabel;
        /** 记录人 */
        private String ownerName;
        /** 责任人 */
        private String assigneeName;
        /** 发生时间，yyyy-MM-dd HH:mm */
        private String happenAt;
        /** 是否重点关注 */
        private boolean focus;
        /** 是否已逾期（仅保障任务） */
        private boolean overdue;
    }

    /** 通知 */
    @Data
    public static class NoticeVO {
        /** 站内通知ID，动态提示为 null */
        private Long noticeId;
        /** 语气：info/warn/danger */
        private String tone;
        /** 标题 */
        private String title;
        /** 说明 */
        private String sub;
        /** 跳转路径 */
        private String path;
        /** 站内通知是否已读，动态提示为 null */
        private Boolean read;
        /** 站内通知时间，yyyy-MM-dd HH:mm */
        private String time;
    }

    /** 本月排班概况 */
    @Data
    public static class MonthPlanVO {
        /** 状态：PUBLISHED/DRAFT/NONE */
        private String status;
        /** 状态描述 */
        private String statusLabel;
        /** 覆盖天数 */
        private int days;
        /** 班次数 */
        private int shifts;
        /** 班组数 */
        private int groups;
        /** 说明 */
        private String text;
    }
}

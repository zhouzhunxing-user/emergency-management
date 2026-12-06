package com.jtzn.emergency.duty.pojo.response.dutySchedule;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 排班生成预览：后端统一运算，前端不再自行推算，避免双套算法漂移。
 */
@Data
public class DutySchedulePreviewVO {

    /** 排班月份 */
    private String scheduleMonth;

    /** 当月天数 */
    private int totalDays;

    /** 已过去、将被保留的天数 */
    private int lockedPastDays;

    /** 参与班次（按配置展示顺序） */
    private List<ShiftInfo> shifts = new ArrayList<>();

    /** 整月明细 */
    private List<DayRow> days = new ArrayList<>();

    /** 班组值班量 */
    private List<GroupStatRow> groupStats = new ArrayList<>();

    /** 最短换班间隔（小时） */
    private double minRestHours;

    /** 连轴转次数（间隔 <= 0） */
    private int zeroRestCount;

    /** 短休次数（0 < 间隔 < 12 小时） */
    private int shortRestCount;

    /** 阻塞问题数 */
    private int blockerCount;

    /** 提醒问题数 */
    private int warningCount;

    /** 问题摘要（前 10 条） */
    private List<DutyScheduleIssueVO> issues = new ArrayList<>();

    /** 班次信息 */
    @Data
    public static class ShiftInfo {
        private Long shiftId;
        private String shiftName;
        private String shiftTime;
        private Integer sortOrder;
    }

    /** 单日明细 */
    @Data
    public static class DayRow {
        private LocalDate dutyDate;
        private String weekday;
        private String specialDateName;
        private boolean locked;
        private List<CellRow> cells = new ArrayList<>();
        private List<String> restGroupNames = new ArrayList<>();
    }

    /** 单格明细 */
    @Data
    public static class CellRow {
        private Long shiftId;
        private Long groupId;
        private String groupName;
        private String leaderName;
        private int memberCount;
    }

    /** 班组值班量统计 */
    @Data
    public static class GroupStatRow {
        private Long groupId;
        private String groupName;
        private String leaderName;
        private int totalShifts;
        private Map<String, Integer> shiftCounts = new LinkedHashMap<>();
        private int restDays;
        private int specialDateDays;
    }
}

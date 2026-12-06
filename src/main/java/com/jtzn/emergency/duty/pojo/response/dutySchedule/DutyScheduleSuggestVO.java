package com.jtzn.emergency.duty.pojo.response.dutySchedule;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 次月排班生成建议：优先承接上月月末轮转，无上月数据时按班次/班组数量推荐模板。
 */
@Data
public class DutyScheduleSuggestVO {

    /** 是否已从上一月承接轮转 */
    private boolean inheritedFromPrevious;

    /** 上一月月份 yyyy-MM */
    private String previousMonth;

    /** 承接说明，供前端蓝色提示条直接展示 */
    private String previousSummary;

    /** 推荐模板标识 */
    private String template;

    /** 参与班次（按配置展示顺序） */
    private List<Long> shiftIds = new ArrayList<>();

    /** 参与班组（按轮转顺序） */
    private List<Long> groupIds = new ArrayList<>();

    /** 每班连值天数 */
    private Integer daysPerTurn = 1;

    /** 轮转方向 */
    private String direction = "FORWARD";

    /** 起始班组 */
    private Long startGroupId;

    /** 起始班次 */
    private Long startShiftId;

    /** 跨月承接偏移量 */
    private Integer initialTurnOffset = 0;

    /** 目标月是否已有草稿 */
    private boolean existingDraft;

    /** 目标月已过去、将被保留的天数 */
    private int lockedPastDays;

    /** 模板提示（如三班三倒的 8 小时短休说明） */
    private String note;
}

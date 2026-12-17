package com.jtzn.emergency.duty.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;

/**
 * 排班自动生成参数快照，序列化后写入 {@code emg_duty_schedule.generate_config}，
 * 供次月「承接上月轮转」推算续接班组、班次与偏移量。
 */
@Data
@NoArgsConstructor
@Slf4j
public class DutyGenerateConfig {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 模板标识：FOUR_THREE / THREE_TWO / FOUR_TWO / THREE_THREE / FIXED / CUSTOM */
    private String template;

    /** 参与班次（按页面展示顺序） */
    private List<Long> shiftIds = new ArrayList<>();

    /** 参与班组（按轮转顺序） */
    private List<Long> groupIds = new ArrayList<>();

    /** 每班连续值守天数，0 表示整月固定 */
    private Integer daysPerTurn = 1;

    /** 轮转方向：FORWARD / BACKWARD */
    private String direction = "FORWARD";

    /** 跨月承接偏移量 */
    private Integer initialTurnOffset = 0;

    /** 本月生成时的起始班组ID（供次月按理论相位精确承接，不受月末临时调班干扰） */
    private Long startGroupId;

    /** 本月生成时的起始班次ID */
    private Long startShiftId;

    /** 本月生成参数的起始日号（默认 1，月中续接重生成时为首个未锁定日号） */
    private Integer startDay = 1;

    public String toJson() {
        try {
            return MAPPER.writeValueAsString(this);
        } catch (Exception ex) {
            log.warn("序列化排班生成参数失败", ex);
            return null;
        }
    }

    public static DutyGenerateConfig fromJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return MAPPER.readValue(json, DutyGenerateConfig.class);
        } catch (Exception ex) {
            log.warn("解析排班生成参数失败：{}", json, ex);
            return null;
        }
    }
}

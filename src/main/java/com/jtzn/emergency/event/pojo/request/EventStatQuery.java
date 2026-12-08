package com.jtzn.emergency.event.pojo.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 事件统计查询条件，对应《开发总纲》4.2.2 节。
 * <p>
 * 统计口径统一由 EventStatService 解释，评估与可视化模块不得绕过本类直接写统计 SQL。
 */
@Data
public class EventStatQuery {

    /** 机构范围，为空表示按当前登录范围 */
    private List<Long> orgIds;

    /** 统计期间开始时间（按发生时间） */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime from;

    /** 统计期间结束时间（按发生时间） */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime to;

    /** 事件类别 */
    private String category;

    /** 事件级别 */
    private String level;

    /** 区域 */
    private String region;

    /** 损失等级：重大、较大、一般、轻微、无损失 */
    private String lossBand;

    /** 路段 */
    private String road;

    /** 是否包含历史导入的事件，默认包含 */
    private Boolean includeHistory;

    /** 时间粒度：DAY/WEEK/MONTH/QUARTER/YEAR */
    private String granularity;

    /** 分组方式：TYPE/TIME/REGION/LEVEL/TIME_TYPE/REGION_LEVEL/TYPE_LOSS */
    private String groupBy;

    /** 仅统计较大及以上（Ⅰ/Ⅱ/Ⅲ级）事件 */
    private Boolean majorOnly;

    /** 已知区域名称，仅由服务端在 region=__OTHER__ 时注入，忽略前端传入 */
    private List<String> knownRegions;
}

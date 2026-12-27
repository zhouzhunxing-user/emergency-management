package com.jtzn.emergency.visualization.pojo.response;

import lombok.Data;

import java.util.List;

/**
 * 可视化筛选栏的选项。
 */
@Data
public class VisualStatOptionsVO {

    /** 事件类别 */
    private List<String> categories;
    /** 事件等级 */
    private List<String> levels;
    /** 区域，来自区域坐标表 */
    private List<String> regions;
    /** 路线列表，供查询统计筛选 */
    private List<String> roads;
}

package com.jtzn.emergency.integration.port;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 行业知识文献共享端口，由数据中台提供。
 */
public interface KnowledgeSharePort {

    /**
     * 拉取数据集。
     *
     * @param dataset 数据集
     * @param from    起始日期
     * @param to      截止日期
     * @return 文献列表，未接入时为空
     */
    List<Map<String, Object>> pull(String dataset, LocalDate from, LocalDate to);
}

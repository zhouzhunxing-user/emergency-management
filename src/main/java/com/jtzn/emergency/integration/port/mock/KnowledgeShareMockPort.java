package com.jtzn.emergency.integration.port.mock;

import com.jtzn.emergency.integration.port.KnowledgeSharePort;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 行业知识文献共享的模拟实现：未接入时返回空列表。
 */
@Service
public class KnowledgeShareMockPort implements KnowledgeSharePort {

    @Override
    public List<Map<String, Object>> pull(String dataset, LocalDate from, LocalDate to) {
        return List.of();
    }
}

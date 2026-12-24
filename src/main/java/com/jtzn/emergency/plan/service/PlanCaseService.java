package com.jtzn.emergency.plan.service;

import cn.hutool.core.text.csv.CsvUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanCase;
import com.jtzn.emergency.plan.entity.PlanDoc;
import com.jtzn.emergency.plan.mapper.PlanCaseMapper;
import com.jtzn.emergency.plan.mapper.PlanDocMapper;
import com.jtzn.emergency.plan.pojo.PlanCaseStep;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.StringWriter;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 历史案例库：维护与导出，供预案比对使用。
 */
@Service
@RequiredArgsConstructor
public class PlanCaseService {

    private final PlanCaseMapper caseMapper;
    private final PlanDocMapper planDocMapper;
    private final PlanSupport support;

    public List<PlanCase> list(String keyword, String eventType) {
        String key = keyword == null ? "" : keyword.strip();
        List<PlanCase> rows = caseMapper.selectList(new LambdaQueryWrapper<PlanCase>()
                        .in(PlanCase::getOrgId, support.readableOrgIds())
                        .eq(StringUtils.hasText(eventType), PlanCase::getEventType, eventType)
                        .orderByDesc(PlanCase::getCaseDate)
                        .orderByDesc(PlanCase::getCaseId)).stream()
                .filter(item -> key.isEmpty() || contains(item.getTitle(), key) || contains(item.getLocation(), key)
                        || contains(item.getKeywords(), key) || contains(item.getSummary(), key))
                .toList();
        // 多机构视图下一次性批量查询机构名称，避免逐条查询造成 N+1
        Map<Long, String> orgNames = support.orgNames(rows.stream()
                .map(PlanCase::getOrgId)
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new)));
        rows.forEach(item -> item.setOrgName(orgNames.get(item.getOrgId())));
        return rows;
    }

    public PlanCase detail(Long id) {
        PlanCase planCase = caseMapper.selectById(id);
        if (planCase == null || !support.readableOrgIds().contains(planCase.getOrgId())) {
            throw new ServiceException("案例不存在或无权查看");
        }
        planCase.setSteps(support.parseList(planCase.getStepsJson(), PlanCaseStep.class));
        planCase.setOrgName(support.orgName(planCase.getOrgId()));
        return planCase;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(PlanCase request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getTitle())) {
            throw new ServiceException("案例标题不能为空");
        }
        if (!StringUtils.hasText(request.getEventType())) {
            throw new ServiceException("请选择事件类别");
        }
        request.setStepsJson(support.toJson(request.getSteps()));
        if (request.getCaseId() == null) {
            request.setOrgId(support.currentOrgId());
            request.setSourceEventId(null);
            if (request.getPlanId() != null) {
                PlanDoc plan = planDocMapper.selectById(request.getPlanId());
                if (plan == null || !Objects.equals(support.currentOrgId(), plan.getOrgId())) {
                    throw new ServiceException("关联预案不存在或不属于本机构");
                }
            }
            caseMapper.insert(request);
            return request.getCaseId();
        }
        PlanCase entity = caseMapper.selectById(request.getCaseId());
        if (entity == null || !Objects.equals(support.currentOrgId(), entity.getOrgId())) {
            throw new ServiceException("只能维护本机构的案例");
        }
        if (request.getPlanId() != null) {
            PlanDoc plan = planDocMapper.selectById(request.getPlanId());
            if (plan == null || !Objects.equals(support.currentOrgId(), plan.getOrgId())) {
                throw new ServiceException("关联预案不存在或不属于本机构");
            }
        }
        request.setOrgId(entity.getOrgId());
        // sourceEventId 由沉淀流程写入，编辑时不允许改写
        request.setSourceEventId(entity.getSourceEventId());
        caseMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<PlanCase>()
                .eq(PlanCase::getCaseId, entity.getCaseId())
                .set(PlanCase::getTitle, request.getTitle())
                .set(PlanCase::getEventType, request.getEventType())
                .set(PlanCase::getLevel, request.getLevel())
                .set(PlanCase::getPlanId, request.getPlanId())
                .set(PlanCase::getCaseDate, request.getCaseDate())
                .set(PlanCase::getLocation, request.getLocation())
                .set(PlanCase::getDuration, request.getDuration())
                .set(PlanCase::getSummary, request.getSummary())
                .set(PlanCase::getResources, request.getResources())
                .set(PlanCase::getEvaluation, request.getEvaluation())
                .set(PlanCase::getKeywords, request.getKeywords())
                .set(PlanCase::getStepsJson, request.getStepsJson()));
        return entity.getCaseId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        support.assertLocalWrite();
        PlanCase entity = caseMapper.selectById(id);
        if (entity == null || !Objects.equals(support.currentOrgId(), entity.getOrgId())) {
            throw new ServiceException("只能删除本机构的案例");
        }
        caseMapper.deleteById(id);
    }

    public String exportCsv() {
        return exportCsv(null, null);
    }

    public String exportCsv(String keyword, String eventType) {
        List<PlanCase> list = list(keyword, eventType);
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine("所属单位", "案例标题", "事件类别", "级别", "发生日期", "地点", "处置时长",
                    "使用资源", "复盘结论");
            for (PlanCase item : list) {
                csv.writeLine(safe(item.getOrgName()), safe(item.getTitle()), safe(item.getEventType()),
                        safe(item.getLevel()), item.getCaseDate() == null ? "" : item.getCaseDate().toString(),
                        safe(item.getLocation()), safe(item.getDuration()), safe(item.getResources()),
                        safe(item.getEvaluation()));
            }
        }
        return "\uFEFF" + output.toString();
    }

    private boolean contains(String source, String key) {
        return source != null && source.contains(key);
    }

    /** 统一走 CsvExportUtils，防公式注入口径全平台一致。 */
    private String safe(Object value) {
        return com.jtzn.emergency.common.export.CsvExportUtils.safe(value);
    }
}

package com.jtzn.emergency.evaluation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.evaluation.entity.EvalIndicator;
import com.jtzn.emergency.evaluation.entity.EvalIndicatorSystem;
import com.jtzn.emergency.evaluation.mapper.EvalIndicatorMapper;
import com.jtzn.emergency.evaluation.mapper.EvalIndicatorSystemMapper;
import com.jtzn.emergency.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 指标体系：三层结构（体系-维度-指标）、发布停用与复制。
 */
@Service
@RequiredArgsConstructor
public class EvalIndicatorService {

    private static final Set<String> EVAL_TYPES = Set.of("SYSTEM", "CAPABILITY", "PLAN", "EFFECT");
    private static final Set<String> SCORE_TYPES = Set.of("MANUAL", "GRADE", "CHECKLIST", "FORMULA");
    private static final Set<String> CALC_CODES = Set.of(
            "DUTY_ATTEND_RATE", "RECORD_ONTIME_RATE", "STAFF_CERT_RATE", "STAFF_SUFFICIENCY",
            "MATERIAL_WARN_RATE", "DRILL_COMPLETION_RATE", "CAMERA_ONLINE_RATE", "EQUIPMENT_INTACT_RATE",
            "TEAM_ARRIVE_SPEED", "TEAM_COMMAND_TIME", "DISPATCH_RESPONSE_TIME", "SCHEME_GENERATE_TIME",
            "PLAN_RES_GAP_RATE", "PLAN_DISPOSE_EFFICIENCY", "COMPLAINT_SATISFACTION", "ARRIVE_PUNCTUALITY");
    private static final String DEFAULT_GRADE_CONFIG =
            "[{\"name\":\"优秀\",\"min\":90},{\"name\":\"良好\",\"min\":80},"
                    + "{\"name\":\"一般\",\"min\":70},{\"name\":\"待提升\",\"min\":0}]";

    private final EvalIndicatorSystemMapper systemMapper;
    private final EvalIndicatorMapper indicatorMapper;
    private final BizScope bizScope;
    private final ObjectMapper objectMapper;

    /**
     * 查询本机构与全局的指标体系。
     *
     * @param evalType 评估类型
     * @param status   状态
     * @param keyword  关键字
     * @return 指标体系列表
     */
    public List<EvalIndicatorSystem> list(String evalType, String status, String keyword) {
        Long orgId = bizScope.currentOrgId();
        List<EvalIndicatorSystem> list = systemMapper.selectList(new LambdaQueryWrapper<EvalIndicatorSystem>()
                .in(EvalIndicatorSystem::getOrgId, List.of(0L, orgId))
                .eq(StringUtils.hasText(evalType), EvalIndicatorSystem::getEvalType, evalType)
                .eq(StringUtils.hasText(status), EvalIndicatorSystem::getStatus, status)
                .orderByAsc(EvalIndicatorSystem::getEvalType)
                .orderByAsc(EvalIndicatorSystem::getOrgId)
                .orderByDesc(EvalIndicatorSystem::getVersionNo)
                .orderByDesc(EvalIndicatorSystem::getSystemId));
        String key = keyword == null ? "" : keyword.strip();
        if (key.isEmpty()) {
            return list;
        }
        return list.stream().filter(item -> contains(item.getSystemName(), key)
                || contains(item.getDescription(), key)).toList();
    }

    /**
     * 指标体系详情，包含维度与指标的树。
     *
     * @param systemId 体系ID
     * @return 体系详情
     */
    public EvalIndicatorSystem detail(Long systemId) {
        EvalIndicatorSystem system = requireReadable(systemId);
        system.setDimensions(tree(systemId));
        return system;
    }

    /**
     * 新增或修改草稿指标体系。
     *
     * @param request 体系与维度指标树
     * @return 体系ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long save(EvalIndicatorSystem request) {
        bizScope.assertLocalWrite();
        if (!StringUtils.hasText(request.getSystemName())) {
            throw new ServiceException("指标体系名称不能为空");
        }
        if (!EVAL_TYPES.contains(request.getEvalType())) {
            throw new ServiceException("评估类型不支持");
        }
        if (request.getSystemName().strip().length() > 100) {
            throw new ServiceException("指标体系名称不能超过100字");
        }
        request.setSystemName(request.getSystemName().strip());
        validateTree(request.getDimensions());
        EvalIndicatorSystem entity;
        if (request.getSystemId() == null) {
            entity = request;
            entity.setSystemId(null);
            entity.setOrgId(bizScope.currentOrgId());
            entity.setVersionNo(1);
            entity.setStatus("DRAFT");
            if (!StringUtils.hasText(entity.getGradeConfig())) {
                entity.setGradeConfig(DEFAULT_GRADE_CONFIG);
            }
            systemMapper.insert(entity);
        } else {
            entity = requireReadable(request.getSystemId());
            if (!"DRAFT".equals(entity.getStatus())) {
                throw new ServiceException("已发布或已停用的指标体系不能修改，请复制后再调整");
            }
            assertEditable(entity);
            // 显式 set：清空描述能真正落库
            systemMapper.update(null, new LambdaUpdateWrapper<EvalIndicatorSystem>()
                    .eq(EvalIndicatorSystem::getSystemId, entity.getSystemId())
                    .set(EvalIndicatorSystem::getSystemName, request.getSystemName())
                    .set(EvalIndicatorSystem::getEvalType, request.getEvalType())
                    .set(EvalIndicatorSystem::getCycleType, request.getCycleType())
                    .set(EvalIndicatorSystem::getGradeConfig, StringUtils.hasText(request.getGradeConfig())
                            ? request.getGradeConfig() : DEFAULT_GRADE_CONFIG)
                    .set(EvalIndicatorSystem::getDescription, truncateText(request.getDescription(), 500)));
            indicatorMapper.delete(new LambdaQueryWrapper<EvalIndicator>()
                    .eq(EvalIndicator::getSystemId, entity.getSystemId()));
        }
        insertTree(entity.getSystemId(), request.getDimensions());
        return entity.getSystemId();
    }

    /**
     * 发布指标体系。
     *
     * @param systemId 体系ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void publish(Long systemId) {
        bizScope.assertLocalWrite();
        EvalIndicatorSystem system = requireReadable(systemId);
        assertEditable(system);
        if (!"DRAFT".equals(system.getStatus())) {
            throw new ServiceException("只有草稿状态的指标体系可以发布");
        }
        validateTree(tree(systemId));
        // 同机构同类型的版本号递增（首个为 1），并自动停用旧发布版本（公共体系 org_id=0 不动）
        // 只统计历史已发布/已停用版本并排除当前草稿自身，避免首次发布被自身的初始版本号顶成 V2
        Integer maxVersion = systemMapper.selectList(new LambdaQueryWrapper<EvalIndicatorSystem>()
                        .eq(EvalIndicatorSystem::getOrgId, system.getOrgId())
                        .eq(EvalIndicatorSystem::getEvalType, system.getEvalType())
                        .ne(EvalIndicatorSystem::getSystemId, systemId)
                        .in(EvalIndicatorSystem::getStatus, List.of("PUBLISHED", "DISABLED")))
                .stream()
                .map(EvalIndicatorSystem::getVersionNo)
                .filter(Objects::nonNull)
                .max(Integer::compareTo)
                .orElse(0);
        int nextVersion = maxVersion + 1;
        systemMapper.update(null, new LambdaUpdateWrapper<EvalIndicatorSystem>()
                .eq(EvalIndicatorSystem::getOrgId, system.getOrgId())
                .eq(EvalIndicatorSystem::getEvalType, system.getEvalType())
                .eq(EvalIndicatorSystem::getStatus, "PUBLISHED")
                .set(EvalIndicatorSystem::getStatus, "DISABLED"));
        int updated = systemMapper.update(null, new LambdaUpdateWrapper<EvalIndicatorSystem>()
                .eq(EvalIndicatorSystem::getSystemId, systemId)
                .eq(EvalIndicatorSystem::getStatus, "DRAFT")
                .set(EvalIndicatorSystem::getStatus, "PUBLISHED")
                .set(EvalIndicatorSystem::getVersionNo, nextVersion));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
    }

    /**
     * 停用指标体系。
     *
     * @param systemId 体系ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void disable(Long systemId) {
        bizScope.assertLocalWrite();
        EvalIndicatorSystem system = requireReadable(systemId);
        assertEditable(system);
        if (!"PUBLISHED".equals(system.getStatus())) {
            throw new ServiceException("只有已发布的指标体系可以停用");
        }
        int updated = systemMapper.update(null, new LambdaUpdateWrapper<EvalIndicatorSystem>()
                .eq(EvalIndicatorSystem::getSystemId, systemId)
                .eq(EvalIndicatorSystem::getStatus, "PUBLISHED")
                .set(EvalIndicatorSystem::getStatus, "DISABLED"));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
    }

    /**
     * 复制为本机构的新草稿版本。
     *
     * @param systemId 源体系ID
     * @return 新体系ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long copy(Long systemId) {
        bizScope.assertLocalWrite();
        EvalIndicatorSystem source = requireReadable(systemId);
        EvalIndicatorSystem target = new EvalIndicatorSystem();
        target.setEvalType(source.getEvalType());
        target.setOrgId(bizScope.currentOrgId());
        // 源名称截断到 94 字再拼后缀，保证总长不超过列宽 100
        String sourceName = source.getSystemName() == null ? "" : source.getSystemName();
        target.setSystemName((sourceName.length() > 94 ? sourceName.substring(0, 94) : sourceName) + "（本单位）");
        target.setVersionNo(1);
        target.setCycleType(source.getCycleType());
        target.setGradeConfig(source.getGradeConfig());
        target.setStatus("DRAFT");
        target.setDescription(source.getDescription());
        systemMapper.insert(target);
        cloneTree(source.getSystemId(), target.getSystemId());
        return target.getSystemId();
    }

    /**
     * 删除草稿指标体系。
     *
     * @param systemId 体系ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long systemId) {
        bizScope.assertLocalWrite();
        EvalIndicatorSystem system = requireReadable(systemId);
        if (!"DRAFT".equals(system.getStatus())) {
            throw new ServiceException("只有草稿状态的指标体系可以删除");
        }
        assertEditable(system);
        int deleted = systemMapper.delete(new LambdaQueryWrapper<EvalIndicatorSystem>()
                .eq(EvalIndicatorSystem::getSystemId, systemId)
                .eq(EvalIndicatorSystem::getStatus, "DRAFT"));
        if (deleted == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        indicatorMapper.delete(new LambdaQueryWrapper<EvalIndicator>()
                .eq(EvalIndicator::getSystemId, systemId));
    }

    private EvalIndicatorSystem requireReadable(Long systemId) {
        EvalIndicatorSystem system = systemMapper.selectById(systemId);
        if (system == null) {
            throw new ServiceException("指标体系不存在");
        }
        if (!Objects.equals(0L, system.getOrgId())
                && !Objects.equals(bizScope.currentOrgId(), system.getOrgId())) {
            throw new ServiceException("无权查看该指标体系");
        }
        return system;
    }

    private void assertEditable(EvalIndicatorSystem system) {
        // 公共指标体系（org_id=0）对所有人只读，需先复制为本单位版本；不再有平台管理员后门
        if (Objects.equals(0L, system.getOrgId())) {
            throw new ServiceException("系统公共指标体系不可直接修改，请先复制为本单位版本");
        }
        if (!Objects.equals(bizScope.currentOrgId(), system.getOrgId())) {
            throw new ServiceException("只能维护本机构的指标体系");
        }
    }

    private List<EvalIndicator> tree(Long systemId) {
        List<EvalIndicator> all = indicatorMapper.selectList(new LambdaQueryWrapper<EvalIndicator>()
                .eq(EvalIndicator::getSystemId, systemId)
                .orderByAsc(EvalIndicator::getLevel)
                .orderByAsc(EvalIndicator::getSortOrder)
                .orderByAsc(EvalIndicator::getIndicatorId));
        List<EvalIndicator> dimensions = new ArrayList<>();
        Map<Long, EvalIndicator> byId = new LinkedHashMap<>();
        for (EvalIndicator row : all) {
            if (Integer.valueOf(1).equals(row.getLevel())) {
                row.setChildren(new ArrayList<>());
                dimensions.add(row);
                byId.put(row.getIndicatorId(), row);
            }
        }
        for (EvalIndicator row : all) {
            if (!Integer.valueOf(2).equals(row.getLevel())) {
                continue;
            }
            EvalIndicator parent = byId.get(row.getParentId());
            if (parent != null) {
                parent.getChildren().add(row);
            }
        }
        return dimensions;
    }

    private void insertTree(Long systemId, List<EvalIndicator> dimensions) {
        int dimensionOrder = 0;
        for (EvalIndicator dimension : dimensions) {
            dimensionOrder++;
            EvalIndicator row = copyIndicator(dimension, systemId, 0L, 1, dimensionOrder);
            indicatorMapper.insert(row);
            int childOrder = 0;
            for (EvalIndicator child : dimension.getChildren()) {
                childOrder++;
                indicatorMapper.insert(copyIndicator(child, systemId, row.getIndicatorId(), 2, childOrder));
            }
        }
    }

    private EvalIndicator copyIndicator(EvalIndicator source, Long systemId, Long parentId, int level, int order) {
        EvalIndicator row = new EvalIndicator();
        row.setSystemId(systemId);
        row.setParentId(parentId);
        row.setLevel(level);
        row.setIndicatorName(source.getIndicatorName().strip());
        row.setWeight(source.getWeight() == null ? BigDecimal.ZERO : source.getWeight());
        row.setScoreType(StringUtils.hasText(source.getScoreType()) ? source.getScoreType() : "MANUAL");
        row.setCalcCode(StringUtils.hasText(source.getCalcCode()) ? source.getCalcCode().strip() : null);
        row.setGradeOptions(StringUtils.hasText(source.getGradeOptions()) ? source.getGradeOptions() : null);
        row.setStandardDesc(source.getStandardDesc());
        row.setEvidenceRequired(source.getEvidenceRequired() == null ? 0 : source.getEvidenceRequired());
        row.setSortOrder(order);
        return row;
    }

    private void cloneTree(Long sourceSystemId, Long targetSystemId) {
        insertTree(targetSystemId, tree(sourceSystemId));
    }

    /**
     * 截断到列宽，避免超长描述触发 SQL 500。
     *
     * @param text 原文
     * @param max  最大长度
     * @return 截断后的文本
     */
    private String truncateText(String text, int max) {
        if (text == null) {
            return null;
        }
        return text.length() <= max ? text : text.substring(0, max);
    }

    private void validateTree(List<EvalIndicator> dimensions) {
        if (dimensions == null || dimensions.isEmpty()) {
            throw new ServiceException("至少需要一个评估维度");
        }
        boolean hasWeighted = false;
        for (EvalIndicator dimension : dimensions) {
            if (!StringUtils.hasText(dimension.getIndicatorName())) {
                throw new ServiceException("评估维度名称不能为空");
            }
            if (dimension.getWeight() == null || dimension.getWeight().compareTo(BigDecimal.ZERO) < 0) {
                throw new ServiceException("维度权重不能小于0");
            }
            if (dimension.getWeight().compareTo(BigDecimal.ZERO) > 0) {
                hasWeighted = true;
            }
            if (dimension.getChildren() == null || dimension.getChildren().isEmpty()) {
                throw new ServiceException("维度“" + dimension.getIndicatorName() + "”至少需要一个指标");
            }
            BigDecimal childWeightSum = BigDecimal.ZERO;
            for (EvalIndicator indicator : dimension.getChildren()) {
                validateIndicator(indicator);
                if (indicator.getWeight() != null) {
                    childWeightSum = childWeightSum.add(indicator.getWeight());
                }
            }
            if (dimension.getWeight().compareTo(BigDecimal.ZERO) > 0
                    && childWeightSum.compareTo(BigDecimal.ZERO) <= 0) {
                throw new ServiceException("计分维度“" + dimension.getIndicatorName() + "”下至少需要一个权重大于0的指标");
            }
        }
        if (!hasWeighted) {
            throw new ServiceException("至少需要一个权重大于0的评估维度");
        }
    }

    private void validateIndicator(EvalIndicator indicator) {
        if (!StringUtils.hasText(indicator.getIndicatorName())) {
            throw new ServiceException("评估指标名称不能为空");
        }
        if (indicator.getWeight() == null || indicator.getWeight().compareTo(BigDecimal.ZERO) < 0) {
            throw new ServiceException("指标权重不能小于0");
        }
        String scoreType = StringUtils.hasText(indicator.getScoreType()) ? indicator.getScoreType() : "MANUAL";
        if (!SCORE_TYPES.contains(scoreType)) {
            throw new ServiceException("指标“" + indicator.getIndicatorName() + "”的评分方式不支持");
        }
        if ("GRADE".equals(scoreType) || "CHECKLIST".equals(scoreType)) {
            validateOptions(indicator);
        }
        if ("FORMULA".equals(scoreType)) {
            if (!StringUtils.hasText(indicator.getCalcCode())) {
                throw new ServiceException("自动取数指标“" + indicator.getIndicatorName() + "”必须选择取数编码");
            }
            if (!CALC_CODES.contains(indicator.getCalcCode())) {
                throw new ServiceException("取数编码不支持：" + indicator.getCalcCode());
            }
        }
    }

    private void validateOptions(EvalIndicator indicator) {
        if (!StringUtils.hasText(indicator.getGradeOptions())) {
            throw new ServiceException("指标“" + indicator.getIndicatorName() + "”必须设置档位");
        }
        try {
            List<?> options = objectMapper.readValue(indicator.getGradeOptions(), List.class);
            if (options.isEmpty()) {
                throw new ServiceException("指标“" + indicator.getIndicatorName() + "”必须设置档位");
            }
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ServiceException("指标“" + indicator.getIndicatorName() + "”的档位格式不正确");
        }
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.contains(keyword);
    }
}

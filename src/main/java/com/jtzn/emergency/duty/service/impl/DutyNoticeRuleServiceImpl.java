package com.jtzn.emergency.duty.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.duty.entity.DutyNoticeRule;
import com.jtzn.emergency.duty.mapper.DutyNoticeRuleMapper;
import com.jtzn.emergency.duty.pojo.request.dutyNotice.DutyNoticeRuleSaveRequest;
import com.jtzn.emergency.duty.pojo.response.dutyNotice.DutyNoticeRuleVO;
import com.jtzn.emergency.duty.service.DutyNoticeRuleService;
import com.jtzn.emergency.duty.support.DutyNoticeCsv;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 通知规则服务实现。
 */
@Service
@RequiredArgsConstructor
public class DutyNoticeRuleServiceImpl implements DutyNoticeRuleService {

    private static final Long DEFAULT_ORG = 0L;
    private static final Set<String> LEVELS = Set.of("INFO", "WARN", "DANGER");
    private static final Set<String> CHANNELS = Set.of("SITE", "SMS", "EMAIL", "WECHAT");
    private static final String CHANNEL_SITE = "SITE";
    private static final int MAX_ROLES = 20;
    private static final int MAX_USERS = 50;

    private final DutyNoticeRuleMapper ruleMapper;

    @Override
    public List<DutyNoticeRuleVO> list() {
        Long orgId = requireOrgId();
        List<DutyNoticeRule> defaults = ruleMapper.selectList(new LambdaQueryWrapper<DutyNoticeRule>()
                .eq(DutyNoticeRule::getOrgId, DEFAULT_ORG)
                .orderByAsc(DutyNoticeRule::getSortOrder)
                .orderByAsc(DutyNoticeRule::getRuleId));
        List<DutyNoticeRule> overrides = ruleMapper.selectList(new LambdaQueryWrapper<DutyNoticeRule>()
                .eq(DutyNoticeRule::getOrgId, orgId));
        List<DutyNoticeRuleVO> result = new ArrayList<>();
        for (DutyNoticeRule base : defaults) {
            DutyNoticeRule effective = overrides.stream()
                    .filter(item -> item.getSceneCode().equals(base.getSceneCode()))
                    .findFirst()
                    .orElse(base);
            boolean customized = effective != base;
            result.add(toVO(effective, customized));
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void save(DutyNoticeRuleSaveRequest request) {
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false)) {
            throw new AccessDeniedException("含下级监管视图只读，请切换为本级后再保存通知规则");
        }
        Long orgId = requireOrgId();
        DutyNoticeRule base = ruleMapper.selectOne(new LambdaQueryWrapper<DutyNoticeRule>()
                .eq(DutyNoticeRule::getOrgId, DEFAULT_ORG)
                .eq(DutyNoticeRule::getSceneCode, request.getSceneCode())
                .last("LIMIT 1"));
        if (base == null) {
            throw new ServiceException("通知场景不存在：" + request.getSceneCode());
        }
        if (StringUtils.hasText(request.getLevel()) && !LEVELS.contains(request.getLevel())) {
            throw new ServiceException("通知级别只能是提示、提醒或紧急");
        }
        List<String> roles = normalizedRoles(request.getReceiverRoles());
        List<Long> userIds = normalizedUsers(request.getReceiverUserIds());
        List<String> escalateRoles = normalizedRoles(request.getEscalateRoles());
        int escalateMinutes = request.getEscalateMinutes() == null
                ? Math.max(0, base.getEscalateMinutes() == null ? 0 : base.getEscalateMinutes())
                : Math.max(0, Math.min(request.getEscalateMinutes(), 10080));
        String channels = normalizedChannels(request.getChannels());

        DutyNoticeRule existing = ruleMapper.selectOne(new LambdaQueryWrapper<DutyNoticeRule>()
                .eq(DutyNoticeRule::getOrgId, orgId)
                .eq(DutyNoticeRule::getSceneCode, request.getSceneCode())
                .last("LIMIT 1"));
        DutyNoticeRule rule = existing == null ? new DutyNoticeRule() : existing;
        if (existing == null) {
            rule.setOrgId(orgId);
            rule.setSceneCode(base.getSceneCode());
            rule.setSceneName(base.getSceneName());
            rule.setModule(base.getModule());
            rule.setSortOrder(base.getSortOrder());
            rule.setDescription(base.getDescription());
        }
        rule.setLevel(StringUtils.hasText(request.getLevel()) ? request.getLevel() : base.getLevel());
        rule.setEnabled(request.getEnabled() == null
                ? (existing == null ? 1 : existing.getEnabled())
                : (request.getEnabled() ? 1 : 0));
        rule.setReceiverRoles(DutyNoticeCsv.join(roles));
        rule.setReceiverUserIds(DutyNoticeCsv.join(userIds));
        rule.setChannels(channels);
        rule.setEscalateMinutes(escalateMinutes);
        rule.setEscalateRoles(DutyNoticeCsv.join(escalateRoles));
        if (existing == null) {
            ruleMapper.insert(rule);
        } else {
            ruleMapper.updateById(rule);
        }
    }

    private List<String> normalizedRoles(List<String> roles) {
        if (roles == null) {
            return new ArrayList<>();
        }
        List<String> cleaned = roles.stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .collect(Collectors.toList());
        if (cleaned.size() > MAX_ROLES) {
            throw new ServiceException("接收角色不能超过 " + MAX_ROLES + " 个");
        }
        return cleaned;
    }

    private List<Long> normalizedUsers(List<Long> userIds) {
        if (userIds == null) {
            return new ArrayList<>();
        }
        List<Long> cleaned = userIds.stream().filter(id -> id != null).distinct().collect(Collectors.toList());
        if (cleaned.size() > MAX_USERS) {
            throw new ServiceException("指定接收人不能超过 " + MAX_USERS + " 人");
        }
        return cleaned;
    }

    private String normalizedChannels(List<String> channels) {
        Set<String> result = new LinkedHashSet<>();
        if (channels != null) {
            for (String channel : channels) {
                if (CHANNELS.contains(channel)) {
                    result.add(channel);
                }
            }
        }
        result.add(CHANNEL_SITE);
        return String.join(",", result);
    }

    private DutyNoticeRuleVO toVO(DutyNoticeRule rule, boolean customized) {
        DutyNoticeRuleVO vo = new DutyNoticeRuleVO();
        vo.setRuleId(rule.getRuleId());
        vo.setSceneCode(rule.getSceneCode());
        vo.setSceneName(rule.getSceneName());
        vo.setModule(rule.getModule());
        vo.setLevel(rule.getLevel());
        vo.setEnabled(Integer.valueOf(1).equals(rule.getEnabled()));
        vo.setReceiverRoles(DutyNoticeCsv.toTextList(rule.getReceiverRoles()));
        vo.setReceiverUserIds(DutyNoticeCsv.toIdList(rule.getReceiverUserIds()));
        vo.setChannels(DutyNoticeCsv.toTextList(rule.getChannels()));
        vo.setEscalateMinutes(rule.getEscalateMinutes());
        vo.setEscalateRoles(DutyNoticeCsv.toTextList(rule.getEscalateRoles()));
        vo.setDescription(rule.getDescription());
        vo.setCustomized(customized);
        return vo;
    }

    private Long requireOrgId() {
        return SecurityUtils.getCurrentOrgId()
                .orElseThrow(() -> new AccessDeniedException("当前机构信息缺失"));
    }
}

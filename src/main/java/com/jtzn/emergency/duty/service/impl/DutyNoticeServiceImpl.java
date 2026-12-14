package com.jtzn.emergency.duty.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.jtzn.emergency.duty.entity.DutyNotice;
import com.jtzn.emergency.duty.entity.DutyNoticeRule;
import com.jtzn.emergency.duty.mapper.DutyNoticeMapper;
import com.jtzn.emergency.duty.mapper.DutyNoticeRuleMapper;
import com.jtzn.emergency.common.notice.NoticeMessage;
import com.jtzn.emergency.common.notice.NoticeVO;
import com.jtzn.emergency.duty.service.DutyNoticeService;
import com.jtzn.emergency.duty.support.DutyNoticeCsv;
import com.jtzn.emergency.integration.port.SmsEmailPort;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 站内通知服务实现：解析规则、去重投递、个人已读维护。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DutyNoticeServiceImpl implements DutyNoticeService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final String CHANNEL_SITE = "SITE";
    private static final int TITLE_LIMIT = 200;
    private static final int CONTENT_LIMIT = 500;
    private static final int LIST_LIMIT = 50;
    private static final int DEFAULT_LIST_LIMIT = 8;

    private final DutyNoticeMapper noticeMapper;
    private final DutyNoticeRuleMapper ruleMapper;
    private final SysUserMapper userMapper;
    private final SmsEmailPort smsEmailPort;

    @Override
    public void push(NoticeMessage message) {
        if (message == null || !StringUtils.hasText(message.getSceneCode())
                || message.getOrgId() == null || !StringUtils.hasText(message.getDedupKey())) {
            return;
        }
        DutyNoticeRule rule = resolveRule(message.getOrgId(), message.getSceneCode());
        if (rule == null || !Integer.valueOf(1).equals(rule.getEnabled())) {
            return;
        }
        List<String> channels = DutyNoticeCsv.toTextList(rule.getChannels());
        boolean siteChannel = channels.contains(CHANNEL_SITE);
        List<String> externalChannels = channels.stream()
                .filter(channel -> !CHANNEL_SITE.equals(channel))
                .distinct()
                .collect(Collectors.toList());
        if (!siteChannel && externalChannels.isEmpty()) {
            return;
        }
        Set<Long> receivers = resolveReceivers(rule, message);
        if (receivers.isEmpty()) {
            return;
        }
        List<SysUser> users = userMapper.selectBatchIds(receivers).stream()
                .filter(user -> Integer.valueOf(1).equals(user.getStatus()))
                .collect(Collectors.toList());
        List<SysUser> delivered = users;
        if (siteChannel) {
            // 站内已投递过的接收人不再走外部通道，避免每分钟扫描重复发短信
            delivered = pushSiteNotices(rule, message, users);
            if (delivered.isEmpty()) {
                return;
            }
        }
        if (!externalChannels.isEmpty()) {
            pushExternalNotices(message, delivered, externalChannels);
        }
    }

    /**
     * 投递站内通知，同一接收人同一去重键只投递一次。
     * <p>
     * 先按 (dedup_key, receiver_id) 批量查出已投递者直接跳过，避免每分钟扫描反复撞唯一键、白耗自增ID；
     * 保留 DuplicateKeyException 兜底并发场景。
     */
    private List<SysUser> pushSiteNotices(DutyNoticeRule rule, NoticeMessage message, List<SysUser> users) {
        List<SysUser> delivered = new ArrayList<>();
        if (users == null || users.isEmpty()) {
            return delivered;
        }
        String dedupKey = truncate(message.getDedupKey(), 160);
        List<Long> receiverIds = users.stream()
                .map(SysUser::getUserId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        Set<Long> deliveredIds = new HashSet<>();
        if (!receiverIds.isEmpty()) {
            List<Long> exists = noticeMapper.selectDeliveredReceiverIds(dedupKey, receiverIds);
            if (exists != null && !exists.isEmpty()) {
                deliveredIds.addAll(exists);
            }
        }
        for (SysUser user : users) {
            if (deliveredIds.contains(user.getUserId())) {
                continue;
            }
            DutyNotice notice = new DutyNotice();
            notice.setOrgId(message.getOrgId());
            notice.setReceiverId(user.getUserId());
            notice.setSceneCode(message.getSceneCode());
            notice.setLevel(StringUtils.hasText(rule.getLevel()) ? rule.getLevel() : "INFO");
            notice.setTitle(truncate(message.getTitle(), TITLE_LIMIT));
            notice.setContent(truncate(message.getContent(), CONTENT_LIMIT));
            notice.setBizType(message.getBizType());
            notice.setBizId(message.getBizId());
            notice.setBizPath(message.getBizPath());
            notice.setDedupKey(dedupKey);
            notice.setReadFlag(0);
            try {
                noticeMapper.insert(notice);
                delivered.add(user);
            } catch (DuplicateKeyException ex) {
                // 并发兜底：其他线程刚插入同一 (receiver_id, dedup_key)，静默跳过
            } catch (RuntimeException ex) {
                log.warn("通知投递失败，场景={}，接收人={}", message.getSceneCode(), user.getUserId(), ex);
            }
        }
        return delivered;
    }

    /**
     * 短信、邮件、企业微信走接入层出站端口；未接入时如实记录模拟结果，不再静默忽略。
     */
    private void pushExternalNotices(NoticeMessage message, List<SysUser> users, List<String> channels) {
        for (String channel : channels) {
            // 按通道取真实接收地址：短信取手机号；系统暂无邮箱与企业微信账号字段，缺失即跳过并告警
            List<String> receivers = users.stream()
                    .map(user -> addressOf(user, channel))
                    .filter(StringUtils::hasText)
                    .distinct()
                    .collect(Collectors.toList());
            if (receivers.isEmpty()) {
                log.warn("外部通知跳过：channel={}，场景={}，无可用联系方式", channel, message.getSceneCode());
                continue;
            }
            try {
                smsEmailPort.send(channel, receivers, truncate(message.getTitle(), TITLE_LIMIT),
                        truncate(message.getContent(), CONTENT_LIMIT));
            } catch (RuntimeException ex) {
                log.warn("外部通知发送失败：channel={}，场景={}", channel, message.getSceneCode(), ex);
            }
        }
    }

    /**
     * 按通道解析接收地址，不再用姓名兜底冒充手机号。
     *
     * @param user    接收人
     * @param channel 渠道 SMS/EMAIL/WECHAT
     * @return 接收地址，无可用地址时返回 null
     */
    private String addressOf(SysUser user, String channel) {
        if ("SMS".equalsIgnoreCase(channel) && StringUtils.hasText(user.getPhone())) {
            return user.getPhone().strip();
        }
        log.warn("通知接收人缺少 {} 联系方式，userId={}", channel, user.getUserId());
        return null;
    }

    @Override
    public List<NoticeVO> list(Boolean unreadOnly, Integer limit) {
        Long userId = requireUserId();
        int size = limit == null || limit <= 0 ? DEFAULT_LIST_LIMIT : Math.min(limit, LIST_LIMIT);
        LambdaQueryWrapper<DutyNotice> wrapper = new LambdaQueryWrapper<DutyNotice>()
                .eq(DutyNotice::getReceiverId, userId);
        if (Boolean.TRUE.equals(unreadOnly)) {
            wrapper.eq(DutyNotice::getReadFlag, 0);
        }
        wrapper.orderByAsc(DutyNotice::getReadFlag)
                .orderByDesc(DutyNotice::getCreateTime)
                .orderByDesc(DutyNotice::getNoticeId)
                .last("LIMIT " + size);
        return noticeMapper.selectList(wrapper).stream().map(this::toVO).collect(Collectors.toList());
    }

    @Override
    public long unreadCount() {
        Long userId = requireUserId();
        return noticeMapper.selectCount(new LambdaQueryWrapper<DutyNotice>()
                .eq(DutyNotice::getReceiverId, userId)
                .eq(DutyNotice::getReadFlag, 0));
    }

    @Override
    public void markRead(Long noticeId) {
        Long userId = requireUserId();
        if (noticeId == null) {
            return;
        }
        noticeMapper.update(null, new LambdaUpdateWrapper<DutyNotice>()
                .eq(DutyNotice::getNoticeId, noticeId)
                .eq(DutyNotice::getReceiverId, userId)
                .eq(DutyNotice::getReadFlag, 0)
                .set(DutyNotice::getReadFlag, 1)
                .set(DutyNotice::getReadAt, LocalDateTime.now(BUSINESS_ZONE)));
    }

    @Override
    public int markAllRead() {
        Long userId = requireUserId();
        return noticeMapper.update(null, new LambdaUpdateWrapper<DutyNotice>()
                .eq(DutyNotice::getReceiverId, userId)
                .eq(DutyNotice::getReadFlag, 0)
                .set(DutyNotice::getReadFlag, 1)
                .set(DutyNotice::getReadAt, LocalDateTime.now(BUSINESS_ZONE)));
    }

    @Override
    public List<Long> receiversByPermission(Long orgId, String permission) {
        if (orgId == null || !StringUtils.hasText(permission)) {
            return new ArrayList<>();
        }
        return new ArrayList<>(noticeMapper.selectUserIdsByPermission(orgId, permission));
    }

    @Override
    public int escalateMinutes(Long orgId, String sceneCode) {
        DutyNoticeRule rule = resolveRule(orgId, sceneCode);
        if (rule == null || rule.getEscalateMinutes() == null) {
            return 0;
        }
        return Math.max(0, rule.getEscalateMinutes());
    }

    /**
     * 解析场景在机构生效的规则：机构配置优先，缺省回退系统默认。
     *
     * @param orgId     机构ID
     * @param sceneCode 场景编码
     * @return 规则，未配置时为 null
     */
    private DutyNoticeRule resolveRule(Long orgId, String sceneCode) {
        List<DutyNoticeRule> rules = ruleMapper.selectList(new LambdaQueryWrapper<DutyNoticeRule>()
                .eq(DutyNoticeRule::getSceneCode, sceneCode)
                .in(DutyNoticeRule::getOrgId, List.of(0L, orgId))
                .orderByDesc(DutyNoticeRule::getOrgId)
                .last("LIMIT 1"));
        return rules.isEmpty() ? null : rules.get(0);
    }

    /**
     * 解析接收人：上下文必发人、规则角色、规则指定人，升级时只取升级角色。
     *
     * @param rule    规则
     * @param message 通知参数
     * @return 接收人ID
     */
    private Set<Long> resolveReceivers(DutyNoticeRule rule, NoticeMessage message) {
        Set<Long> receivers = new LinkedHashSet<>();
        if (message.isEscalate()) {
            if (rule.getEscalateMinutes() == null || rule.getEscalateMinutes() <= 0) {
                return receivers;
            }
            receivers.addAll(roleReceivers(message.getOrgId(), rule.getEscalateRoles()));
            receivers.remove(message.getExcludeUserId());
            return receivers;
        }
        if (message.getReceiverIds() != null) {
            receivers.addAll(message.getReceiverIds());
        }
        receivers.addAll(roleReceivers(message.getOrgId(), rule.getReceiverRoles()));
        receivers.addAll(DutyNoticeCsv.toIdList(rule.getReceiverUserIds()));
        receivers.remove(message.getExcludeUserId());
        receivers.remove(null);
        return receivers;
    }

    /**
     * 按角色解析机构内用户。
     *
     * @param orgId 机构ID
     * @param roles 角色编码文本
     * @return 用户ID
     */
    private List<Long> roleReceivers(Long orgId, String roles) {
        List<String> codes = DutyNoticeCsv.toTextList(roles);
        if (codes.isEmpty()) {
            return new ArrayList<>();
        }
        return noticeMapper.selectUserIdsByRoleCodes(orgId, codes);
    }

    private NoticeVO toVO(DutyNotice entity) {
        NoticeVO vo = new NoticeVO();
        vo.setNoticeId(entity.getNoticeId());
        vo.setSceneCode(entity.getSceneCode());
        vo.setLevel(entity.getLevel());
        vo.setTitle(entity.getTitle());
        vo.setContent(entity.getContent());
        vo.setBizType(entity.getBizType());
        vo.setBizId(entity.getBizId());
        vo.setBizPath(entity.getBizPath());
        vo.setRead(Objects.equals(entity.getReadFlag(), 1));
        vo.setCreateTime(entity.getCreateTime());
        return vo;
    }

    private Long requireUserId() {
        return SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new AccessDeniedException("登录已失效"));
    }

    private String truncate(String text, int limit) {
        if (text == null) {
            return null;
        }
        return text.length() <= limit ? text : text.substring(0, limit);
    }
}

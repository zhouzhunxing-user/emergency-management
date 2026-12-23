package com.jtzn.emergency.plan.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.common.notice.NoticeService;
import com.jtzn.emergency.common.notice.NoticeMessage;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.plan.entity.PlanTemplate;
import com.jtzn.emergency.common.sequence.BizNoGenerator;
import com.jtzn.emergency.common.template.CommonTemplateService;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 应急预案模块的机构范围、操作人、JSON 与通知支撑。
 */
@Component
@RequiredArgsConstructor
public class PlanSupport {

    private final BizScope bizScope;
    private final ObjectMapper objectMapper;
    private final NoticeService noticeService;
    private final CommonTemplateService templateService;
    private final SysOrgMapper orgMapper;
    private final BizNoGenerator bizNoGenerator;

    public Long currentOrgId() {
        return bizScope.currentOrgId();
    }

    public Set<Long> readableOrgIds() {
        return new java.util.LinkedHashSet<>(bizScope.readableOrgIds());
    }

    public boolean includeChildren() {
        return bizScope.includeChildren();
    }

    public void assertLocalWrite() {
        bizScope.assertLocalWrite();
    }

    public Long userId() {
        return bizScope.userId();
    }

    public String userName() {
        return bizScope.userName();
    }

    public String orgName(Long orgId) {
        return bizScope.orgName(orgId);
    }

    public Map<Long, String> orgNames(Set<Long> orgIds) {
        Map<Long, String> map = new LinkedHashMap<>();
        if (orgIds == null || orgIds.isEmpty()) {
            return map;
        }
        for (Long orgId : orgIds) {
            if (orgId != null) {
                map.put(orgId, orgName(orgId));
            }
        }
        return map;
    }

    public boolean hasPermission(String permission) {
        return bizScope.hasPermission(permission);
    }

    /**
     * 指定机构的全部上级机构ID（不包含本机构自身）。
     */
    public Set<Long> ancestorOrgIds(Long orgId) {
        Set<Long> ids = new java.util.LinkedHashSet<>();
        if (orgId == null) {
            return ids;
        }
        SysOrg org = orgMapper.selectById(orgId);
        if (org != null && StringUtils.hasText(org.getOrgPath())) {
            for (String part : org.getOrgPath().split("/")) {
                if (!StringUtils.hasText(part)) {
                    continue;
                }
                try {
                    long parsed = Long.parseLong(part);
                    if (parsed != orgId) {
                        ids.add(parsed);
                    }
                } catch (NumberFormatException ignored) {
                    // 路径异常时忽略
                }
            }
        }
        return ids;
    }

    /**
     * 判断模板是否对指定机构可见/可用（本机构自有，或上级/全平台已发布共享模板）。
     */
    public boolean isTemplateVisibleTo(PlanTemplate template, Long orgId) {
        if (template == null || orgId == null) {
            return false;
        }
        if (orgId.equals(template.getOrgId())) {
            return true;
        }
        if (!"PUBLISHED".equals(template.getStatus())) {
            return false;
        }
        String scope = StringUtils.hasText(template.getShareScope()) ? template.getShareScope() : "LOCAL";
        if ("ALL".equals(scope)) {
            return true;
        }
        return "DESCENDANTS".equals(scope) && ancestorOrgIds(orgId).contains(template.getOrgId());
    }

    /**
     * 参考文件可见范围：本机构及上级机构（上级下发的预案与制度对本级可见）。
     */
    public Set<Long> visibleRefOrgIds() {
        Long orgId = currentOrgId();
        Set<Long> ids = new java.util.LinkedHashSet<>();
        ids.add(orgId);
        ids.addAll(ancestorOrgIds(orgId));
        return ids;
    }

    /**
     * 序列化为 JSON，空值返回 null。
     */
    public String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("预案内容序列化失败", ex);
        }
    }

    /**
     * 反序列化列表，空值返回空列表。
     */
    public <T> List<T> parseList(String json, Class<T> clazz) {
        if (!StringUtils.hasText(json)) {
            return new ArrayList<>();
        }
        try {
            return objectMapper.readValue(json, objectMapper.getTypeFactory()
                    .constructCollectionType(List.class, clazz));
        } catch (Exception ex) {
            throw new IllegalStateException("预案内容解析失败", ex);
        }
    }

    /**
     * 反序列化 Map 列表，空值返回空列表。
     */
    public List<Map<String, Object>> parseMapList(String json) {
        if (!StringUtils.hasText(json)) {
            return new ArrayList<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<Map<String, Object>>>() {
            });
        } catch (Exception ex) {
            throw new IllegalStateException("预案内容解析失败", ex);
        }
    }

    /**
     * 按权限定位接收人并投递站内通知。
     *
     * @param orgId      机构ID
     * @param scene      场景编码
     * @param permission 接收人权限码
     * @param bizType    业务类型
     * @param bizId      业务ID
     * @param bizPath    前端跳转路径
     * @param dedupKey   去重键
     * @param vars       模板变量
     */
    public void notifyByPermission(Long orgId, String scene, String permission, String bizType, Long bizId,
                                   String bizPath, String dedupKey, Map<String, String> vars) {
        List<Long> receivers = noticeService.receiversByPermission(orgId, permission);
        if (receivers == null || receivers.isEmpty()) {
            return;
        }
        String title = templateService.title(orgId, scene, vars);
        if (!StringUtils.hasText(title)) {
            return;
        }
        noticeService.push(NoticeMessage.builder()
                .sceneCode(scene)
                .orgId(orgId)
                .bizType(bizType)
                .bizId(bizId)
                .bizPath(bizPath)
                .title(title)
                .content(templateService.content(orgId, scene, vars))
                .dedupKey(dedupKey)
                .receiverIds(receivers)
                .build());
    }

    /**
     * 按多个权限码合并接收人后<b>只投递一条</b>站内通知。
     * <p>
     * 同一用户可能同时具备多个权限码（如既有 {@code plan:doc:edit} 又有 {@code plan:doc:create}），
     * 若逐权限码分别推送会收到重复消息，因此这里先合并去重再统一投递。
     *
     * @param orgId       机构ID
     * @param scene       场景编码
     * @param permissions 接收人权限码列表
     * @param bizType     业务类型
     * @param bizId       业务ID
     * @param bizPath     前端跳转路径
     * @param dedupKey    去重键（不含权限码，保证一人只收一条）
     * @param vars        模板变量
     */
    public void notifyByPermissions(Long orgId, String scene, List<String> permissions, String bizType, Long bizId,
                                    String bizPath, String dedupKey, Map<String, String> vars) {
        if (permissions == null || permissions.isEmpty()) {
            return;
        }
        Set<Long> receivers = new java.util.LinkedHashSet<>();
        for (String permission : permissions) {
            List<Long> part = noticeService.receiversByPermission(orgId, permission);
            if (part != null) {
                receivers.addAll(part);
            }
        }
        receivers.remove(null);
        if (receivers.isEmpty()) {
            return;
        }
        notifyToUsers(orgId, new ArrayList<>(receivers), scene, bizType, bizId, bizPath, dedupKey, vars);
    }

    /**
     * 向多个指定用户投递同一条站内通知。
     *
     * @param orgId     机构ID
     * @param userIds   接收人
     * @param scene     场景编码
     * @param bizType   业务类型
     * @param bizId     业务ID
     * @param bizPath   前端跳转路径
     * @param dedupKey  去重键
     * @param vars      模板变量
     */
    public void notifyToUsers(Long orgId, List<Long> userIds, String scene, String bizType, Long bizId,
                              String bizPath, String dedupKey, Map<String, String> vars) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        String title = templateService.title(orgId, scene, vars);
        if (!StringUtils.hasText(title)) {
            return;
        }
        noticeService.push(NoticeMessage.builder()
                .sceneCode(scene)
                .orgId(orgId)
                .bizType(bizType)
                .bizId(bizId)
                .bizPath(bizPath)
                .title(title)
                .content(templateService.content(orgId, scene, vars))
                .dedupKey(dedupKey)
                .receiverIds(userIds)
                .build());
    }

    /**
     * 向指定用户投递站内通知。
     */
    public void notifyToUser(Long orgId, Long userId, String scene, String bizType, Long bizId,
                             String bizPath, String dedupKey, Map<String, String> vars) {
        if (userId == null) {
            return;
        }
        String title = templateService.title(orgId, scene, vars);
        if (!StringUtils.hasText(title)) {
            return;
        }
        noticeService.push(NoticeMessage.builder()
                .sceneCode(scene)
                .orgId(orgId)
                .bizType(bizType)
                .bizId(bizId)
                .bizPath(bizPath)
                .title(title)
                .content(templateService.content(orgId, scene, vars))
                .dedupKey(dedupKey)
                .receiverIds(List.of(userId))
                .build());
    }

    /**
     * 机构范围内所有具备某权限的用户，合并去重。
     */
    public List<Long> receiversByPermission(Long orgId, String permission) {
        return noticeService.receiversByPermission(orgId, permission);
    }

    /**
     * 逗号分隔文本转列表。
     */
    public List<String> split(String text) {
        if (!StringUtils.hasText(text)) {
            return new ArrayList<>();
        }
        List<String> list = new ArrayList<>();
        for (String item : text.split(",")) {
            if (StringUtils.hasText(item)) {
                list.add(item.strip());
            }
        }
        return list;
    }

    /**
     * 列表转逗号分隔文本。
     */
    public String join(List<String> values) {
        return values == null || values.isEmpty() ? null : String.join(",", values);
    }

    /**
     * 生成业务编号，如 YA-20261201-003。
     * <p>
     * 统一走号段发号器：全局递增，删除历史单据后也不会重号。
     */
    public String nextNo(String prefix) {
        return bizNoGenerator.nextDailyNo(prefix, 0L, 3);
    }

    /**
     * 按已有最大主键生成业务编号。
     *
     * @deprecated 已由统一号段发号器取代，仅为兼容历史调用保留，新代码请用 {@link #nextNo(String)}。
     */
    @Deprecated
    public String nextNoByMaxId(String prefix, Long maxId) {
        return nextNo(prefix);
    }

    /**
     * 组装通知变量。
     */
    public Map<String, String> vars(String... pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1] == null ? "" : pairs[i + 1]);
        }
        return map;
    }
}

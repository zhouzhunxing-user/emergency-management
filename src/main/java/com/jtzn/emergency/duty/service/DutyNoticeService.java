package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.duty.pojo.response.dutyNotice.DutyNoticeVO;
import com.jtzn.emergency.duty.support.DutyNoticeMessage;

import java.util.List;

/**
 * 站内通知服务：业务侧只描述事件，接收人由通知规则解析。
 */
public interface DutyNoticeService {

    /**
     * 按场景规则投递通知。
     *
     * @param message 通知内容与业务关联
     */
    void push(DutyNoticeMessage message);

    /**
     * 查询当前用户的通知。
     *
     * @param unreadOnly 是否只看未读
     * @param limit      返回条数，最大 50
     * @return 通知列表，未读优先
     */
    List<DutyNoticeVO> list(Boolean unreadOnly, Integer limit);

    /**
     * 当前用户未读数。
     *
     * @return 未读数量
     */
    long unreadCount();

    /**
     * 标记单条通知已读，仅本人可操作。
     *
     * @param noticeId 通知ID
     */
    void markRead(Long noticeId);

    /**
     * 标记当前用户全部通知已读。
     *
     * @return 更新条数
     */
    int markAllRead();

    /**
     * 查询机构内拥有指定按钮权限的用户，供业务事件定位经办人。
     *
     * @param orgId      机构ID
     * @param permission 权限标识
     * @return 用户ID
     */
    List<Long> receiversByPermission(Long orgId, String permission);

    /**
     * 查询场景在机构生效的升级时限。
     *
     * @param orgId     机构ID
     * @param sceneCode 场景编码
     * @return 分钟数，0 表示不升级
     */
    int escalateMinutes(Long orgId, String sceneCode);
}

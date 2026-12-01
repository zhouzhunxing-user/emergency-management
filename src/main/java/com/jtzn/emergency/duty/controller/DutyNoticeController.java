package com.jtzn.emergency.duty.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.duty.pojo.response.dutyNotice.DutyNoticeVO;
import com.jtzn.emergency.duty.service.DutyNoticeService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 站内通知接口：只看本人的通知，登录即可访问。
 */
@RestController
@RequestMapping("/emgDutyNotice")
public class DutyNoticeController {

    @Resource
    private DutyNoticeService dutyNoticeService;

    /**
     * 查询本人通知。
     *
     * @param unreadOnly 是否只看未读
     * @param limit      返回条数
     * @return 通知列表
     */
    @GetMapping("/list")
    public ApiResult<List<DutyNoticeVO>> list(@RequestParam(required = false) Boolean unreadOnly,
                                              @RequestParam(required = false) Integer limit) {
        return ApiResult.ok(dutyNoticeService.list(unreadOnly, limit));
    }

    /**
     * 本人未读通知数。
     *
     * @return 未读数量
     */
    @GetMapping("/unread-count")
    public ApiResult<Long> unreadCount() {
        return ApiResult.ok(dutyNoticeService.unreadCount());
    }

    /**
     * 标记单条通知已读。
     *
     * @param noticeId 通知ID
     * @return 操作结果
     */
    @PostMapping("/{noticeId}/read")
    public ApiResult<Void> markRead(@PathVariable Long noticeId) {
        dutyNoticeService.markRead(noticeId);
        return ApiResult.ok();
    }

    /**
     * 标记全部通知已读。
     *
     * @return 更新条数
     */
    @PostMapping("/read-all")
    public ApiResult<Integer> markAllRead() {
        return ApiResult.ok(dutyNoticeService.markAllRead());
    }
}

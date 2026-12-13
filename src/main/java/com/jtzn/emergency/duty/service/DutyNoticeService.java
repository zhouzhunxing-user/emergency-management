package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.common.notice.NoticeService;

/**
 * 站内通知服务：历史调用方保持原类型，能力由公共 {@link NoticeService} 统一提供。
 * <p>
 * 保留本接口是为了让应急值守模块内部（排班、交接、巡查等）继续按原语义依赖；
 * 跨模块调用请直接依赖 {@link NoticeService}，避免重新引入「资源 ↔ 值守」循环依赖。
 */
public interface DutyNoticeService extends NoticeService {
}

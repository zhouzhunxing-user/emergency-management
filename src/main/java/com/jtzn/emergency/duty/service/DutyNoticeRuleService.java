package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.duty.pojo.request.dutyNotice.DutyNoticeRuleSaveRequest;
import com.jtzn.emergency.duty.pojo.response.dutyNotice.DutyNoticeRuleVO;

import java.util.List;

/**
 * 通知规则服务：机构维护接收人与通知方式，未自定义时沿用系统默认。
 */
public interface DutyNoticeRuleService {

    /**
     * 查询当前机构生效的通知规则。
     *
     * @return 规则列表
     */
    List<DutyNoticeRuleVO> list();

    /**
     * 保存当前机构的通知规则覆盖。
     *
     * @param request 保存参数
     */
    void save(DutyNoticeRuleSaveRequest request);
}

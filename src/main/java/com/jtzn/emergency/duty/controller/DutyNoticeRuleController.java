package com.jtzn.emergency.duty.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.duty.pojo.request.dutyNotice.DutyNoticeRuleSaveRequest;
import com.jtzn.emergency.duty.pojo.response.dutyNotice.DutyNoticeRuleVO;
import com.jtzn.emergency.duty.service.DutyNoticeRuleService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 通知规则配置接口，供业务配置页维护。
 */
@RestController
@RequestMapping("/emgDutyNoticeRule")
public class DutyNoticeRuleController {

    @Resource
    private DutyNoticeRuleService dutyNoticeRuleService;

    /**
     * 查询当前机构生效的通知规则。
     *
     * @return 规则列表
     */
    @GetMapping("/list")
    @PreAuthorize("hasAuthority('emg:config:view')")
    public ApiResult<List<DutyNoticeRuleVO>> list() {
        return ApiResult.ok(dutyNoticeRuleService.list());
    }

    /**
     * 保存当前机构的通知规则。
     *
     * @param request 保存参数
     * @return 操作结果
     */
    @PostMapping
    @PreAuthorize("hasAuthority('emg:config:duty:notice:edit')")
    public ApiResult<Void> save(@RequestBody @Valid DutyNoticeRuleSaveRequest request) {
        dutyNoticeRuleService.save(request);
        return ApiResult.ok();
    }
}

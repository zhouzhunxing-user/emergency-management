package com.jtzn.emergency.system.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.system.pojo.request.ScheduledJobSaveRequest;
import com.jtzn.emergency.system.pojo.response.ScheduledJobRunVO;
import com.jtzn.emergency.system.pojo.response.ScheduledJobVO;
import com.jtzn.emergency.system.service.SysScheduledJobService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 统一可视化定时任务管理接口。
 */
@RestController
@RequestMapping("/sysScheduledJob")
public class SysScheduledJobController {

    @Resource
    private SysScheduledJobService scheduledJobService;

    /**
     * 当前机构生效的任务列表。
     *
     * @param module  模块筛选
     * @param enabled 启用状态筛选
     * @param keyword 关键词
     * @return 任务列表
     */
    @GetMapping("/list")
    @PreAuthorize("hasAnyAuthority('emg:config:job:view','emg:config:job:edit','emg:config:job:run')")
    public ApiResult<List<ScheduledJobVO>> list(@RequestParam(required = false) String module,
                                                @RequestParam(required = false) Integer enabled,
                                                @RequestParam(required = false) String keyword) {
        return ApiResult.ok(scheduledJobService.list(module, enabled, keyword));
    }

    /**
     * 保存任务触发配置（保存后下一次心跳立即生效）。
     *
     * @param request 保存请求
     * @return 操作结果
     */
    @PostMapping("/save")
    @PreAuthorize("hasAuthority('emg:config:job:edit')")
    public ApiResult<Void> save(@RequestBody @Valid ScheduledJobSaveRequest request) {
        scheduledJobService.save(request);
        return ApiResult.ok();
    }

    /**
     * 恢复系统默认配置。
     *
     * @param jobCode 任务编码
     * @return 操作结果
     */
    @PostMapping("/reset/{jobCode}")
    @PreAuthorize("hasAuthority('emg:config:job:edit')")
    public ApiResult<Void> reset(@PathVariable String jobCode) {
        scheduledJobService.reset(jobCode);
        return ApiResult.ok();
    }

    /**
     * 立即执行一次。
     *
     * @param jobCode 任务编码
     * @return 本次执行流水
     */
    @PostMapping("/run/{jobCode}")
    @PreAuthorize("hasAuthority('emg:config:job:run')")
    public ApiResult<ScheduledJobRunVO> run(@PathVariable String jobCode) {
        return ApiResult.ok(scheduledJobService.run(jobCode));
    }

    /**
     * 分页查询执行流水。
     *
     * @param jobCode  任务编码
     * @param status   执行结果
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页流水
     */
    @GetMapping("/runs")
    @PreAuthorize("hasAnyAuthority('emg:config:job:view','emg:config:job:edit','emg:config:job:run')")
    public ApiResult<PageResult<ScheduledJobRunVO>> runs(@RequestParam(required = false) String jobCode,
                                                         @RequestParam(required = false) String status,
                                                         @RequestParam(defaultValue = "1") Integer pageNum,
                                                         @RequestParam(defaultValue = "10") Integer pageSize) {
        return ApiResult.ok(scheduledJobService.runs(jobCode, status, pageNum, pageSize));
    }
}

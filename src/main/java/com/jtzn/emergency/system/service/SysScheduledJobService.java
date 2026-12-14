package com.jtzn.emergency.system.service;

import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.system.pojo.request.ScheduledJobSaveRequest;
import com.jtzn.emergency.system.pojo.response.ScheduledJobRunVO;
import com.jtzn.emergency.system.pojo.response.ScheduledJobVO;

import java.util.List;

/**
 * 统一可视化定时任务管理服务。
 */
public interface SysScheduledJobService {

    /**
     * 当前机构生效的任务列表：ORG 任务本机构覆盖优先、缺省继承系统默认；平台级任务仅授权可见。
     *
     * @param module  模块筛选（可选）
     * @param enabled 启用状态筛选（可选）
     * @param keyword 关键词（任务名称/编码，可选）
     * @return 任务列表
     */
    List<ScheduledJobVO> list(String module, Integer enabled, String keyword);

    /**
     * 保存任务触发配置：目标机构由服务端决定，保存后下一次心跳直接生效。
     *
     * @param request 保存请求
     */
    void save(ScheduledJobSaveRequest request);

    /**
     * 恢复系统默认：仅允许重置 ORG 任务，逻辑删除当前机构覆盖行。
     *
     * @param jobCode 任务编码
     */
    void reset(String jobCode);

    /**
     * 立即执行一次：ORG 任务仅对本机构执行，GLOBAL 任务须平台权限。
     *
     * @param jobCode 任务编码
     * @return 本次执行流水
     */
    ScheduledJobRunVO run(String jobCode);

    /**
     * 分页查询执行流水，严格按可读机构范围过滤。
     *
     * @param jobCode  任务编码（可选）
     * @param status   执行结果（可选）
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页流水
     */
    PageResult<ScheduledJobRunVO> runs(String jobCode, String status, Integer pageNum, Integer pageSize);
}

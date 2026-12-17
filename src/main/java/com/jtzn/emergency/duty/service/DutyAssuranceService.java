package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.entity.DutyAssuranceTask;
import com.jtzn.emergency.duty.pojo.request.dutyAssurance.DutyAssuranceActionRequest;
import com.jtzn.emergency.duty.pojo.request.dutyAssurance.DutyAssuranceAssignRequest;
import com.jtzn.emergency.duty.pojo.request.dutyAssurance.DutyAssuranceCreateRequest;
import com.jtzn.emergency.duty.pojo.request.dutyAssurance.DutyAssuranceUpdateRequest;
import com.jtzn.emergency.duty.pojo.response.dutyAssurance.DutyAssuranceVO;
import com.jtzn.emergency.system.pojo.response.UserOption;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * 保障任务服务。
 */
public interface DutyAssuranceService {

    /**
     * 分页查询保障任务。
     *
     * @param status  状态
     * @param keyword 关键词
     * @param mine    只看我承办
     * @param todo    只看待我办理
     * @param page    页码
     * @param size    每页条数
     * @return 分页结果
     */
    PageResult<DutyAssuranceTask> list(String status, String keyword, boolean mine, boolean todo, int page, int size);

    /**
     * 当前可读机构范围内保障任务全量状态汇总。
     *
     * @param keyword 关键词
     * @param mine    只看我承办
     * @return 状态统计（todo/accept/completed）
     */
    Map<String, Long> summary(String keyword, boolean mine);

    /**
     * 任务详情。
     *
     * @param taskId 任务ID
     * @return 详情
     */
    DutyAssuranceVO detail(Long taskId);

    /**
     * 可承办人员。
     *
     * @return 人员选项
     */
    List<UserOption> candidates();

    /**
     * 新建任务。
     *
     * @param request 请求
     * @return 详情
     */
    DutyAssuranceVO create(DutyAssuranceCreateRequest request);

    /**
     * 评估改进建议转办专用建单：不校验 {@code emg:duty:assurance:create}，由调用方校验评估权限。
     * 其余本机构、时限、优先级与责任人校验与 {@link #create} 完全一致。
     *
     * @param request 请求
     * @return 详情
     */
    DutyAssuranceVO createForEvalImprovement(DutyAssuranceCreateRequest request);

    /**
     * 编辑任务（仅待办理或已退回任务可编辑）。
     *
     * @param taskId  任务ID
     * @param request 请求
     * @return 详情
     */
    DutyAssuranceVO update(Long taskId, DutyAssuranceUpdateRequest request);

    /**
     * 重新分配承办人。
     *
     * @param taskId  任务ID
     * @param request 请求
     * @return 详情
     */
    DutyAssuranceVO assign(Long taskId, DutyAssuranceAssignRequest request);

    /**
     * 办理动作。
     *
     * @param taskId  任务ID
     * @param request 请求
     * @return 详情
     */
    DutyAssuranceVO act(Long taskId, DutyAssuranceActionRequest request);

    /**
     * 上传附件。
     *
     * @param taskId 任务ID
     * @param file   文件
     * @return 附件ID
     */
    Long uploadAttachment(Long taskId, MultipartFile file);

    /**
     * 下载附件。
     *
     * @param attachmentId 附件ID
     * @return 文件流
     */
    ResponseEntity<Resource> downloadAttachment(Long attachmentId);

    /**
     * 逻辑删除保障任务。
     *
     * @param taskId 任务ID
     */
    void delete(Long taskId);
}

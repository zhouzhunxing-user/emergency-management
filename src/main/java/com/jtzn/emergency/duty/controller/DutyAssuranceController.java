package com.jtzn.emergency.duty.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.entity.DutyAssuranceTask;
import com.jtzn.emergency.duty.pojo.request.dutyAssurance.DutyAssuranceActionRequest;
import com.jtzn.emergency.duty.pojo.request.dutyAssurance.DutyAssuranceAssignRequest;
import com.jtzn.emergency.duty.pojo.request.dutyAssurance.DutyAssuranceCreateRequest;
import com.jtzn.emergency.duty.pojo.request.dutyAssurance.DutyAssuranceUpdateRequest;
import com.jtzn.emergency.duty.pojo.response.dutyAssurance.DutyAssuranceVO;
import com.jtzn.emergency.duty.service.DutyAssuranceService;
import com.jtzn.emergency.system.pojo.response.UserOption;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * 保障任务接口。
 */
@RestController
@RequestMapping("/emgDutyAssurance")
@RequiredArgsConstructor
public class DutyAssuranceController {

    private final DutyAssuranceService service;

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
    @GetMapping("/list")
    @PreAuthorize("hasAuthority('emg:duty:assurance:list')")
    public ApiResult<PageResult<DutyAssuranceTask>> list(@RequestParam(required = false) String status,
                                                         @RequestParam(required = false) String keyword,
                                                         @RequestParam(defaultValue = "false") boolean mine,
                                                         @RequestParam(defaultValue = "false") boolean todo,
                                                         @RequestParam(defaultValue = "1") int page,
                                                         @RequestParam(defaultValue = "20") int size) {
        return ApiResult.ok(service.list(status, keyword, mine, todo, page, size));
    }

    /**
     * 当前范围内保障任务状态全量汇总。
     *
     * @param keyword 关键词
     * @param mine    只看我承办
     * @return 待办、待验收、已完成数量
     */
    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('emg:duty:assurance:list')")
    public ApiResult<Map<String, Long>> summary(@RequestParam(required = false) String keyword,
                                                @RequestParam(defaultValue = "false") boolean mine) {
        return ApiResult.ok(service.summary(keyword, mine));
    }

    /**
     * 任务详情。
     *
     * @param id 任务ID
     * @return 详情
     */
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('emg:duty:assurance:list')")
    public ApiResult<DutyAssuranceVO> detail(@PathVariable Long id) {
        return ApiResult.ok(service.detail(id));
    }

    /**
     * 可承办人员。
     *
     * @return 人员选项
     */
    @GetMapping("/candidates")
    @PreAuthorize("hasAnyAuthority('emg:duty:assurance:assign', 'emg:duty:assurance:create', 'eval:task:confirm')")
    public ApiResult<List<UserOption>> candidates() {
        return ApiResult.ok(service.candidates());
    }

    /**
     * 新建保障任务。
     *
     * @param request 请求
     * @return 详情
     */
    @PostMapping
    @PreAuthorize("hasAuthority('emg:duty:assurance:create')")
    public ApiResult<DutyAssuranceVO> create(@Valid @RequestBody DutyAssuranceCreateRequest request) {
        return ApiResult.ok(service.create(request));
    }

    /**
     * 编辑保障任务（仅待办理或已退回任务可编辑）。
     *
     * @param id      任务ID
     * @param request 请求
     * @return 详情
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('emg:duty:assurance:create', 'emg:duty:assurance:assign')")
    public ApiResult<DutyAssuranceVO> update(@PathVariable Long id,
                                             @Valid @RequestBody DutyAssuranceUpdateRequest request) {
        return ApiResult.ok(service.update(id, request));
    }

    /**
     * 重新分配承办人。
     *
     * @param id      任务ID
     * @param request 请求
     * @return 详情
     */
    @PostMapping("/{id}/assign")
    @PreAuthorize("hasAuthority('emg:duty:assurance:assign')")
    public ApiResult<DutyAssuranceVO> assign(@PathVariable Long id,
                                             @Valid @RequestBody DutyAssuranceAssignRequest request) {
        return ApiResult.ok(service.assign(id, request));
    }

    /**
     * 办理动作。
     *
     * @param id      任务ID
     * @param request 请求
     * @return 详情
     */
    @PostMapping("/{id}/actions")
    @PreAuthorize("hasAuthority('emg:duty:assurance:work') or hasAuthority('emg:duty:assurance:accept')"
            + " or hasAuthority('emg:duty:assurance:assign')")
    public ApiResult<DutyAssuranceVO> act(@PathVariable Long id,
                                          @Valid @RequestBody DutyAssuranceActionRequest request) {
        return ApiResult.ok(service.act(id, request));
    }

    /**
     * 上传任务附件。
     *
     * @param id   任务ID
     * @param file 文件
     * @return 附件ID
     */
    @PostMapping("/{id}/attachment")
    @PreAuthorize("hasAuthority('emg:duty:assurance:create') or hasAuthority('emg:duty:assurance:assign')"
            + " or hasAuthority('emg:duty:assurance:work')")
    public ApiResult<Long> upload(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return ApiResult.ok(service.uploadAttachment(id, file));
    }

    /**
     * 下载任务附件。
     *
     * @param attachmentId 附件ID
     * @return 文件流
     */
    @GetMapping("/attachment/{attachmentId}/download")
    @PreAuthorize("hasAuthority('emg:duty:assurance:list')")
    public ResponseEntity<Resource> download(@PathVariable Long attachmentId) {
        return service.downloadAttachment(attachmentId);
    }

    /**
     * 逻辑删除保障任务（仅待办理或已取消任务可删除）。
     *
     * @param id 任务ID
     * @return 空结果
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('emg:duty:assurance:delete')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ApiResult.ok();
    }
}

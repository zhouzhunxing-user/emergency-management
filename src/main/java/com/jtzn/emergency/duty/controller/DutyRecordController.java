package com.jtzn.emergency.duty.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordAddRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordAssignRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordEditRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordFocusRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordLinkEventRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordProcessRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordReviewRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordQueryRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordAttachmentVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordSummaryVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordTypeCountVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordVO;
import com.jtzn.emergency.duty.service.DutyRecordService;
import com.jtzn.emergency.system.log.OperationLogRecorder;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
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

import java.time.LocalDate;
import java.util.List;

/**
 * 信息记录接口，台账统一处理登记、查看、转派、办结和归档。
 */
@RestController
@RequestMapping("/emgDutyRecord")
public class DutyRecordController {

    /** 业务时区：统计日期默认值按北京时间计算 */
    private static final java.time.ZoneId BUSINESS_ZONE = java.time.ZoneId.of("Asia/Shanghai");

    /** 信息记录服务 */
    @Resource
    private DutyRecordService dutyRecordService;

    /** 操作留痕记录器 */
    @Resource
    private OperationLogRecorder operationLogRecorder;

    /**
     * 手工登记
     *
     * @param param 新增参数
     * @return 新建记录
     */
    @PostMapping
    @PreAuthorize("hasAuthority('emg:duty:record:create')")
    public ApiResult<DutyRecordVO> add(@RequestBody @Valid DutyRecordAddRequest param) {
        return ApiResult.ok(dutyRecordService.add(param));
    }

    /**
     * 编辑
     *
     * @param param 编辑参数
     * @return 统一响应
     */
    @PutMapping
    @PreAuthorize("hasAuthority('emg:duty:record:edit')")
    public ApiResult<Void> edit(@RequestBody @Valid DutyRecordEditRequest param) {
        dutyRecordService.edit(param);
        return ApiResult.ok();
    }

    /**
     * 详情
     *
     * @param id 主键ID
     * @return 统一响应
     */
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('emg:duty:record:list')")
    public ApiResult<DutyRecordVO> getById(@PathVariable Long id) {
        return ApiResult.ok(dutyRecordService.findById(id));
    }

    /**
     * 当前单位可指派人员选项
     *
     * @return 人员选项
     */
    @GetMapping("/assignee-options")
    @PreAuthorize("hasAnyAuthority('emg:duty:record:list','emg:duty:comm:list','emg:duty:patrol:list')")
    public ApiResult<List<com.jtzn.emergency.system.pojo.response.UserOption>> assigneeOptions() {
        return ApiResult.ok(dutyRecordService.assigneeOptions());
    }

    /**
     * 顶部统计
     *
     * @param date 统计日期，默认今天
     * @return 统一响应
     */
    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('emg:duty:record:list')")
    public ApiResult<DutyRecordSummaryVO> summary(@RequestParam(required = false) String date) {
        LocalDate statDate = StringUtils.hasText(date) ? LocalDate.parse(date)
                : LocalDate.now(BUSINESS_ZONE);
        return ApiResult.ok(dutyRecordService.summary(statDate));
    }

    /**
     * 按类型统计当前可见范围的事项数量
     *
     * @return 统一响应
     */
    @GetMapping("/type-counts")
    @PreAuthorize("hasAuthority('emg:duty:record:list')")
    public ApiResult<DutyRecordTypeCountVO> typeCounts() {
        return ApiResult.ok(dutyRecordService.typeCounts());
    }

    /**
     * 分页查询
     *
     * @param param 查询参数
     * @return 统一响应
     */
    @PostMapping("/page")
    @PreAuthorize("hasAuthority('emg:duty:record:list')")
    public ApiResult<IPage<DutyRecordVO>> page(@RequestBody DutyRecordQueryRequest param) {
        return ApiResult.ok(dutyRecordService.page(param));
    }

    /**
     * 列表查询
     *
     * @param param 查询参数
     * @return 统一响应
     */
    @PostMapping("/list")
    @PreAuthorize("hasAuthority('emg:duty:record:list')")
    public ApiResult<List<DutyRecordVO>> list(@RequestBody DutyRecordQueryRequest param) {
        List<DutyRecordVO> rows = dutyRecordService.list(param);
        if (Boolean.TRUE.equals(param.getExportFlag())) {
            operationLogRecorder.record("信息记录", "导出", "值班记录", "导出 " + rows.size() + " 条事项");
        }
        return ApiResult.ok(rows);
    }

    /**
     * 处理事项
     *
     * @param param 处理参数
     * @return 统一响应
     */
    @PostMapping("/process")
    @PreAuthorize("hasAuthority('emg:duty:record:process')")
    public ApiResult<Void> process(@RequestBody @Valid DutyRecordProcessRequest param) {
        dutyRecordService.process(param);
        return ApiResult.ok();
    }

    /**
     * 复核办结事项；不通过时退回整改。
     *
     * @param param 复核参数
     * @return 统一响应
     */
    @PostMapping("/review")
    @PreAuthorize("hasAuthority('emg:duty:record:review')")
    public ApiResult<Void> review(@RequestBody @Valid DutyRecordReviewRequest param) {
        dutyRecordService.review(param);
        return ApiResult.ok();
    }

    /**
     * 转派事项
     *
     * @param param 转派参数
     * @return 统一响应
     */
    @PostMapping("/assign")
    @PreAuthorize("hasAuthority('emg:duty:record:assign')")
    public ApiResult<Void> assign(@RequestBody @Valid DutyRecordAssignRequest param) {
        dutyRecordService.assign(param);
        return ApiResult.ok();
    }

    /**
     * 标记或取消重点关注
     *
     * @param param 关注参数
     * @return 统一响应
     */
    @PostMapping("/focus")
    @PreAuthorize("hasAuthority('emg:duty:record:focus')")
    public ApiResult<Void> focus(@RequestBody @Valid DutyRecordFocusRequest param) {
        dutyRecordService.focus(param);
        return ApiResult.ok();
    }

    /**
     * 归档事项
     *
     * @param id 主键ID
     * @return 统一响应
     */
    @PostMapping("/{id}/archive")
    @PreAuthorize("hasAuthority('emg:duty:record:archive')")
    public ApiResult<Void> archive(@PathVariable Long id) {
        dutyRecordService.archive(id);
        return ApiResult.ok();
    }

    /**
     * 关联事件：关联已有事件或登记为新事件。
     *
     * @param id      记录ID
     * @param request 关联参数
     * @return 空结果
     */
    @PostMapping("/{id}/link-event")
    @PreAuthorize("hasAuthority('event:link')")
    public ApiResult<Void> linkEvent(@PathVariable Long id,
                                     @RequestBody DutyRecordLinkEventRequest request) {
        dutyRecordService.linkEvent(id, request);
        return ApiResult.ok();
    }

    /**
     * 上传附件
     *
     * @param file 文件
     * @return 附件响应
     */
    @PostMapping("/attachment")
    @PreAuthorize("hasAuthority('emg:duty:record:attachment')")
    public ApiResult<DutyRecordAttachmentVO> uploadAttachment(@RequestParam("file") MultipartFile file) {
        return ApiResult.ok(dutyRecordService.uploadAttachment(file));
    }

    /**
     * 下载附件
     *
     * @param attachmentId 附件ID
     * @return 文件响应
     */
    @GetMapping("/attachment/{attachmentId}/download")
    @PreAuthorize("hasAuthority('emg:duty:record:list')")
    public ResponseEntity<org.springframework.core.io.Resource> downloadAttachment(@PathVariable Long attachmentId) {
        return dutyRecordService.downloadAttachment(attachmentId);
    }

    /**
     * 删除
     *
     * @param id 主键ID
     * @return 统一响应
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('emg:duty:record:delete')")
    public ApiResult<Void> deleteById(@PathVariable Long id) {
        dutyRecordService.deleteById(id);
        return ApiResult.ok();
    }
}

package com.jtzn.emergency.duty.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.duty.service.DutyDocumentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** 值班收发文工作台接口。 */
@RestController
@RequestMapping("/emgDutyDocument")
@RequiredArgsConstructor
public class DutyDocumentController {
    private final DutyDocumentService service;

    @GetMapping("/list")
    @PreAuthorize("hasAuthority('emg:duty:document:list')")
    public ApiResult<List<Map<String,Object>>> list(@RequestParam(required=false) String keyword,
            @RequestParam(required=false) String type,@RequestParam(required=false) String status,
            @RequestParam(defaultValue="false") boolean ack,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int size) {
        return ApiResult.ok(service.list(keyword,type,status,ack,page,size));
    }
    @GetMapping("/page") @PreAuthorize("hasAuthority('emg:duty:document:list')")
    public ApiResult<Map<String,Object>> page(@RequestParam(required=false) String keyword,
            @RequestParam(required=false) String type,@RequestParam(required=false) String status,
            @RequestParam(defaultValue="false") boolean ack,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int size) {
        return ApiResult.ok(service.page(keyword,type,status,ack,page,size));
    }

    @GetMapping("/{id}") @PreAuthorize("hasAuthority('emg:duty:document:list')")
    public ApiResult<Map<String,Object>> detail(@PathVariable long id){return ApiResult.ok(service.detail(id));}
    @GetMapping("/candidates") @PreAuthorize("hasAuthority('emg:duty:document:distribute')")
    public ApiResult<List<Map<String,Object>>> candidates(){return ApiResult.ok(service.candidates());}

    /**
     * 系统内启用机构候选（排除当前机构），供来文/主送单位与跨机构下发选择。
     *
     * @return 机构列表
     */
    @GetMapping("/org-options")
    @PreAuthorize("hasAnyAuthority('emg:duty:document:list','emg:duty:document:create','emg:duty:document:distribute')")
    public ApiResult<List<Map<String, Object>>> orgOptions() {
        return ApiResult.ok(service.orgOptions());
    }
    @PostMapping @PreAuthorize("hasAuthority('emg:duty:document:create')")
    public ApiResult<Map<String,Object>> create(@Valid @RequestBody DocumentRequest r){return ApiResult.ok(service.create(r.toService()));}
    @PutMapping("/{id}") @PreAuthorize("hasAuthority('emg:duty:document:create')")
    public ApiResult<Map<String,Object>> update(@PathVariable long id,@RequestParam int version,@Valid @RequestBody DocumentRequest r){return ApiResult.ok(service.update(id,version,r.toService()));}

    @PostMapping("/{id}/cancel") @PreAuthorize("hasAuthority('emg:duty:document:create')")
    public ApiResult<Map<String,Object>> cancel(@PathVariable long id,@Valid @RequestBody VersionRequest r){return ApiResult.ok(service.cancel(id,r.version()));}

    @PostMapping("/{id}/submit") @PreAuthorize("hasAuthority('emg:duty:document:create')")
    public ApiResult<Map<String,Object>> submit(@PathVariable long id,@Valid @RequestBody VersionRequest r){return ApiResult.ok(service.submit(id,r.version()));}
    @PostMapping("/{id}/approval") @PreAuthorize("hasAuthority('emg:duty:document:approve')")
    public ApiResult<Map<String,Object>> approve(@PathVariable long id,@Valid @RequestBody ApprovalRequest r){return ApiResult.ok(service.approve(id,r.version(),r.approved(),r.opinion()));}
    @PostMapping("/{id}/distribution") @PreAuthorize("hasAuthority('emg:duty:document:distribute')")
    public ApiResult<Map<String,Object>> distribute(@PathVariable long id,@Valid @RequestBody DistributionRequest r){return ApiResult.ok(service.distribute(id,r.version(),r.userIds(),r.targetOrgIds()));}
    @PostMapping("/{id}/acknowledge") @PreAuthorize("hasAuthority('emg:duty:document:list')")
    public ApiResult<Map<String,Object>> acknowledge(@PathVariable long id,@RequestBody(required=false) RemarkRequest r){return ApiResult.ok(service.acknowledge(id,r==null?null:r.remark()));}

    /**
     * 接收机构确认跨机构来文签收。
     *
     * @param id 目标收文ID
     * @param r  签收说明
     * @return 详情
     */
    @PostMapping("/{id}/acknowledge-org")
    @PreAuthorize("hasAuthority('emg:duty:document:list')")
    public ApiResult<Map<String, Object>> acknowledgeOrg(@PathVariable long id,
                                                         @RequestBody(required = false) RemarkRequest r) {
        return ApiResult.ok(service.acknowledgeOrg(id, r == null ? null : r.remark()));
    }
    @PostMapping("/{id}/archive") @PreAuthorize("hasAuthority('emg:duty:document:distribute')")
    public ApiResult<Map<String,Object>> archive(@PathVariable long id,@Valid @RequestBody VersionRequest r){return ApiResult.ok(service.archive(id,r.version()));}

    /**
     * 上传收发文附件。
     *
     * @param id   收发文ID
     * @param file 附件
     * @return 详情
     */
    @PostMapping("/{id}/attachment")
    @PreAuthorize("hasAuthority('emg:duty:document:attachment')")
    public ApiResult<Map<String,Object>> uploadAttachment(@PathVariable long id,
                                                          @RequestParam("file") MultipartFile file) {
        return ApiResult.ok(service.uploadAttachment(id, file));
    }

    /**
     * 下载收发文附件。
     *
     * @param attachmentId 附件ID
     * @return 文件流
     */
    @GetMapping("/attachment/{attachmentId}/download")
    @PreAuthorize("hasAuthority('emg:duty:document:list')")
    public ResponseEntity<Resource> downloadAttachment(@PathVariable long attachmentId) {
        return service.downloadAttachment(attachmentId);
    }

    /**
     * 逻辑删除收发文（仅草稿、退回或已撤销可删除）。
     *
     * @param id      收发文ID
     * @param version 乐观锁版本号
     * @return 空结果
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('emg:duty:document:delete')")
    public ApiResult<Void> delete(@PathVariable long id, @RequestParam int version) {
        service.delete(id, version);
        return ApiResult.ok();
    }

    public record DocumentRequest(@NotBlank @Size(max=80) String documentNo,@NotBlank String documentType,
        @NotBlank @Size(max=40) String category,@NotBlank @Size(max=200) String title,
        @NotBlank String content,String confidentiality,LocalDate retentionUntil,
        @Size(max=120) String counterpartyUnit,LocalDate docDate,Boolean submitImmediately,
        Long counterpartyOrgId){
        DutyDocumentService.DocumentRequest toService(){return new DutyDocumentService.DocumentRequest(documentNo,documentType,category,title,content,confidentiality,retentionUntil,counterpartyUnit,docDate,submitImmediately,counterpartyOrgId);}
    }
    public record VersionRequest(@NotNull Integer version){}
    public record ApprovalRequest(@NotNull Integer version,boolean approved,@NotBlank @Size(max=1000) String opinion){}
    public record DistributionRequest(@NotNull Integer version,
        @Size(max=100) List<Long> userIds,
        @Size(max=50) List<Long> targetOrgIds){}
    public record RemarkRequest(@Size(max=500) String remark){}
}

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
    @GetMapping("/{id}") @PreAuthorize("hasAuthority('emg:duty:document:list')")
    public ApiResult<Map<String,Object>> detail(@PathVariable long id){return ApiResult.ok(service.detail(id));}
    @GetMapping("/candidates") @PreAuthorize("hasAuthority('emg:duty:document:distribute')")
    public ApiResult<List<Map<String,Object>>> candidates(){return ApiResult.ok(service.candidates());}
    @PostMapping @PreAuthorize("hasAuthority('emg:duty:document:create')")
    public ApiResult<Map<String,Object>> create(@Valid @RequestBody DocumentRequest r){return ApiResult.ok(service.create(r.toService()));}
    @PostMapping("/{id}/submit") @PreAuthorize("hasAuthority('emg:duty:document:create')")
    public ApiResult<Map<String,Object>> submit(@PathVariable long id,@Valid @RequestBody VersionRequest r){return ApiResult.ok(service.submit(id,r.version()));}
    @PostMapping("/{id}/approval") @PreAuthorize("hasAuthority('emg:duty:document:approve')")
    public ApiResult<Map<String,Object>> approve(@PathVariable long id,@Valid @RequestBody ApprovalRequest r){return ApiResult.ok(service.approve(id,r.version(),r.approved(),r.opinion()));}
    @PostMapping("/{id}/distribution") @PreAuthorize("hasAuthority('emg:duty:document:distribute')")
    public ApiResult<Map<String,Object>> distribute(@PathVariable long id,@Valid @RequestBody DistributionRequest r){return ApiResult.ok(service.distribute(id,r.version(),r.userIds()));}
    @PostMapping("/{id}/acknowledge") @PreAuthorize("hasAuthority('emg:duty:document:list')")
    public ApiResult<Map<String,Object>> acknowledge(@PathVariable long id,@RequestBody(required=false) RemarkRequest r){return ApiResult.ok(service.acknowledge(id,r==null?null:r.remark()));}
    @PostMapping("/{id}/archive") @PreAuthorize("hasAuthority('emg:duty:document:distribute')")
    public ApiResult<Map<String,Object>> archive(@PathVariable long id,@Valid @RequestBody VersionRequest r){return ApiResult.ok(service.archive(id,r.version()));}

    public record DocumentRequest(@NotBlank @Size(max=80) String documentNo,@NotBlank String documentType,
        @NotBlank @Size(max=40) String category,@NotBlank @Size(max=200) String title,
        @NotBlank String content,String confidentiality,LocalDate retentionUntil){
        DutyDocumentService.DocumentRequest toService(){return new DutyDocumentService.DocumentRequest(documentNo,documentType,category,title,content,confidentiality,retentionUntil);}
    }
    public record VersionRequest(@NotNull Integer version){}
    public record ApprovalRequest(@NotNull Integer version,boolean approved,@NotBlank @Size(max=1000) String opinion){}
    public record DistributionRequest(@NotNull Integer version,@NotNull @Size(min=1,max=100) List<Long> userIds){}
    public record RemarkRequest(@Size(max=500) String remark){}
}

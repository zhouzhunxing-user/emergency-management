package com.jtzn.emergency.common.attachment.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.common.attachment.pojo.AttachmentVO;
import com.jtzn.emergency.common.attachment.service.AttachmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 统一附件接口：权限由调用方业务决定，控制器只要求登录，服务层做范围与只读校验。
 */
@RestController
@RequestMapping("/emgAttachment")
@RequiredArgsConstructor
public class AttachmentController {

    private final AttachmentService attachmentService;

    /**
     * 查询附件列表。
     *
     * @param bizType 业务类型
     * @param bizId   业务对象ID
     * @return 附件列表
     */
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResult<List<AttachmentVO>> list(@RequestParam String bizType,
                                              @RequestParam Long bizId) {
        return ApiResult.ok(attachmentService.list(bizType, bizId));
    }

    /**
     * 上传附件。
     *
     * @param bizType  业务类型
     * @param bizId    业务对象ID
     * @param category 附件分类
     * @param file     文件
     * @return 附件ID
     */
    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResult<Long> upload(@RequestParam String bizType,
                                  @RequestParam Long bizId,
                                  @RequestParam(required = false) String category,
                                  @RequestParam("file") MultipartFile file) {
        return ApiResult.ok(attachmentService.upload(bizType, bizId, category, file));
    }

    /**
     * 下载附件。
     *
     * @param id 附件ID
     * @return 文件响应
     */
    @GetMapping("/{id}/download")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Resource> download(@PathVariable Long id) {
        return attachmentService.download(id);
    }

    /**
     * 删除附件。
     *
     * @param id 附件ID
     * @return 空结果
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ApiResult<Void> delete(@PathVariable Long id) {
        attachmentService.delete(id);
        return ApiResult.ok();
    }
}

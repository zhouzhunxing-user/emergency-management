package com.jtzn.emergency.plan.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.file.AttachmentSecurityPolicy;
import com.jtzn.emergency.common.file.FileStorageService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanAttachment;
import com.jtzn.emergency.plan.entity.PlanBasisDoc;
import com.jtzn.emergency.plan.entity.PlanDisposal;
import com.jtzn.emergency.plan.entity.PlanDrill;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.mapper.PlanAttachmentMapper;
import com.jtzn.emergency.plan.mapper.PlanBasisDocMapper;
import com.jtzn.emergency.plan.mapper.PlanDisposalMapper;
import com.jtzn.emergency.plan.mapper.PlanDrillMapper;
import com.jtzn.emergency.plan.mapper.PlanEventMapper;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 预案附件：参考文件、事件过程视频/轨迹/指令。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PlanAttachmentService {

    private static final Set<String> TYPES = Set.of("BASIS_DOC", "EVENT", "DISPOSAL", "DRILL");
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final PlanAttachmentMapper attachmentMapper;
    private final PlanBasisDocMapper basisDocMapper;
    private final PlanEventMapper eventMapper;
    private final PlanDisposalMapper disposalMapper;
    private final PlanDrillMapper drillMapper;
    private final PlanSupport support;
    private final SysUserMapper userMapper;
    private final FileStorageService fileStorageService;

    /** 单附件上限，默认 20MB：事件过程视频、轨迹附件比普通文档大 */
    @Value("${emergency.file.plan-max-bytes:20971520}")
    private long maxBytes;

    public List<Map<String, Object>> list(String bizType, Long bizId) {
        assertReadableBiz(bizType, bizId);
        List<PlanAttachment> rows = attachmentMapper.selectList(new LambdaQueryWrapper<PlanAttachment>()
                .eq(PlanAttachment::getBizType, bizType)
                .eq(PlanAttachment::getBizId, bizId)
                .orderByDesc(PlanAttachment::getAttachmentId));
        Set<Long> uploaderIds = rows.stream()
                .map(PlanAttachment::getUploadedBy)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> uploaderNames = uploaderIds.isEmpty()
                ? Collections.emptyMap()
                : userMapper.selectBatchIds(uploaderIds).stream()
                        .collect(Collectors.toMap(SysUser::getUserId,
                                u -> u.getNickName() == null ? "" : u.getNickName(), (a, b) -> a));
        return rows.stream().map(item -> toVO(item, uploaderNames)).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long upload(String bizType, Long bizId, String category, MultipartFile file) {
        assertWritableBiz(bizType, bizId);
        assertBizWritePermission(bizType);
        if (file == null || file.isEmpty()) {
            throw new ServiceException("请选择要上传的文件");
        }
        if (file.getSize() > maxBytes) {
            throw new ServiceException("单个附件不能超过 " + (maxBytes / 1024 / 1024) + "MB");
        }
        FileStorageService.StoredFile stored = fileStorageService.store(file, "plan-attachments", maxBytes);
        String storedName = stored.storedName();
        PlanAttachment attachment = new PlanAttachment();
        attachment.setOrgId(support.currentOrgId());
        attachment.setBizType(bizType);
        attachment.setBizId(bizId);
        attachment.setCategory(StringUtils.hasText(category) ? category : "其他");
        attachment.setFileName(stored.originalName());
        attachment.setStoredName(storedName);
        attachment.setFileSize(stored.size());
        attachment.setContentType(stored.contentType());
        attachment.setUploadedBy(support.userId());
        try {
            attachmentMapper.insert(attachment);
        } catch (RuntimeException ex) {
            // 数据库写入失败时回收已落盘的物理文件，避免留下孤儿文件
            fileStorageService.delete("plan-attachments/" + storedName);
            throw ex;
        }
        log.info("预案附件上传：bizType={}，bizId={}，id={}", bizType, bizId, attachment.getAttachmentId());
        return attachment.getAttachmentId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long attachmentId) {
        PlanAttachment attachment = attachmentMapper.selectById(attachmentId);
        if (attachment == null) {
            throw new ServiceException("附件不存在");
        }
        assertWritableBiz(attachment.getBizType(), attachment.getBizId());
        // 通过上面两步即具备该 bizType 的写权限，本人上传与他人上传的本机构附件均可删除
        assertBizWritePermission(attachment.getBizType());
        attachmentMapper.deleteById(attachmentId);
        fileStorageService.delete("plan-attachments/" + attachment.getStoredName());
    }

    /**
     * 按业务单据批量删除附件（含磁盘文件），供参考文件删除时级联清理。
     *
     * @param bizType 业务类型
     * @param bizId   业务ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteByBiz(String bizType, Long bizId) {
        if (!StringUtils.hasText(bizType) || bizId == null) {
            return;
        }
        List<PlanAttachment> rows = attachmentMapper.selectList(new LambdaQueryWrapper<PlanAttachment>()
                .eq(PlanAttachment::getBizType, bizType)
                .eq(PlanAttachment::getBizId, bizId));
        if (rows.isEmpty()) {
            return;
        }
        attachmentMapper.delete(new LambdaQueryWrapper<PlanAttachment>()
                .eq(PlanAttachment::getBizType, bizType)
                .eq(PlanAttachment::getBizId, bizId));
        for (PlanAttachment attachment : rows) {
            fileStorageService.delete("plan-attachments/" + attachment.getStoredName());
        }
    }

    public ResponseEntity<Resource> download(Long attachmentId) {
        PlanAttachment attachment = attachmentMapper.selectById(attachmentId);
        if (attachment == null) {
            throw new ServiceException("附件不存在");
        }
        assertReadableBiz(attachment.getBizType(), attachment.getBizId());
        InputStream inputStream = fileStorageService.openStream("plan-attachments/" + attachment.getStoredName());
        // 不再透传数据库里的客户端 contentType：按扩展名映射安全类型 + 防嗅探头
        return AttachmentSecurityPolicy.applyDownloadHeaders(ResponseEntity.ok(), attachment.getFileName())
                .body(new InputStreamResource(inputStream));
    }

    /**
     * 在线预览附件（图片、PDF、视频、文本），按安全白名单返回 inline 响应头。
     */
    public ResponseEntity<Resource> preview(Long attachmentId) {
        PlanAttachment attachment = attachmentMapper.selectById(attachmentId);
        if (attachment == null) {
            throw new ServiceException("附件不存在");
        }
        assertReadableBiz(attachment.getBizType(), attachment.getBizId());
        String name = attachment.getFileName() == null ? "" : attachment.getFileName().toLowerCase(java.util.Locale.ROOT);
        org.springframework.http.MediaType mediaType;
        if (name.endsWith(".png")) {
            mediaType = org.springframework.http.MediaType.IMAGE_PNG;
        } else if (name.endsWith(".jpg") || name.endsWith(".jpeg")) {
            mediaType = org.springframework.http.MediaType.IMAGE_JPEG;
        } else if (name.endsWith(".gif")) {
            mediaType = org.springframework.http.MediaType.IMAGE_GIF;
        } else if (name.endsWith(".webp")) {
            mediaType = org.springframework.http.MediaType.parseMediaType("image/webp");
        } else if (name.endsWith(".pdf")) {
            mediaType = org.springframework.http.MediaType.APPLICATION_PDF;
        } else if (name.endsWith(".mp4")) {
            mediaType = org.springframework.http.MediaType.parseMediaType("video/mp4");
        } else if (name.endsWith(".webm")) {
            mediaType = org.springframework.http.MediaType.parseMediaType("video/webm");
        } else if (name.endsWith(".txt") || name.endsWith(".csv") || name.endsWith(".json") || name.endsWith(".log")) {
            mediaType = org.springframework.http.MediaType.parseMediaType("text/plain;charset=UTF-8");
        } else {
            return download(attachmentId);
        }
        InputStream inputStream = fileStorageService.openStream("plan-attachments/" + attachment.getStoredName());
        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "inline")
                .header("X-Content-Type-Options", "nosniff")
                .contentType(mediaType)
                .body(new InputStreamResource(inputStream));
    }

    private void assertReadableBiz(String bizType, Long bizId) {
        if (!TYPES.contains(bizType)) {
            throw new ServiceException("附件业务类型不支持");
        }
        if (bizId == null) {
            throw new ServiceException("附件业务ID不能为空");
        }
        Set<Long> orgIds = support.readableOrgIds();
        boolean exists = switch (bizType) {
            case "BASIS_DOC" -> {
                PlanBasisDoc doc = basisDocMapper.selectById(bizId);
                yield doc != null && support.visibleRefOrgIds().contains(doc.getOrgId());
            }
            case "EVENT" -> {
                PlanEvent event = eventMapper.selectById(bizId);
                yield event != null && orgIds.contains(event.getOrgId());
            }
            case "DRILL" -> {
                PlanDrill drill = drillMapper.selectById(bizId);
                yield drill != null && orgIds.contains(drill.getOrgId());
            }
            default -> {
                PlanDisposal disposal = disposalMapper.selectById(bizId);
                yield disposal != null && orgIds.contains(disposal.getOrgId());
            }
        };
        if (!exists) {
            throw new ServiceException("业务单据不存在或不在当前范围");
        }
    }

    /**
     * 写/删附件严格校验：必须处于本级视图，且业务单据归属本机构（防止下级删改上级参考文件附件）。
     */
    private void assertWritableBiz(String bizType, Long bizId) {
        support.assertLocalWrite();
        if (!TYPES.contains(bizType)) {
            throw new ServiceException("附件业务类型不支持");
        }
        if (bizId == null) {
            throw new ServiceException("附件业务ID不能为空");
        }
        Long localOrgId = support.currentOrgId();
        boolean owned = switch (bizType) {
            case "BASIS_DOC" -> {
                PlanBasisDoc doc = basisDocMapper.selectById(bizId);
                yield doc != null && localOrgId.equals(doc.getOrgId());
            }
            case "EVENT" -> {
                PlanEvent event = eventMapper.selectById(bizId);
                yield event != null && localOrgId.equals(event.getOrgId());
            }
            case "DRILL" -> {
                PlanDrill drill = drillMapper.selectById(bizId);
                yield drill != null && localOrgId.equals(drill.getOrgId());
            }
            default -> {
                PlanDisposal disposal = disposalMapper.selectById(bizId);
                yield disposal != null && localOrgId.equals(disposal.getOrgId());
            }
        };
        if (!owned) {
            throw new ServiceException("只能维护本机构业务单据的附件");
        }
    }

    /**
     * 按业务类型判断附件写权限：参考文件要 plan:ref:edit，演练要 plan:drill:edit，事件/方案要事件侧任一写权限。
     *
     * @param bizType 业务类型
     * @return 是否具备该类型附件写权限
     */
    private boolean hasBizWritePermission(String bizType) {
        return switch (bizType) {
            case "BASIS_DOC" -> support.hasPermission("plan:ref:edit");
            case "DRILL" -> support.hasPermission("plan:drill:edit");
            default -> support.hasPermission("plan:event:generate")
                    || support.hasPermission("plan:event:push")
                    || support.hasPermission("plan:event:close");
        };
    }

    /**
     * 按业务类型校验附件写权限：参考文件要 plan:ref:edit，事件/方案要事件侧任一写权限。
     *
     * @param bizType 业务类型
     */
    private void assertBizWritePermission(String bizType) {
        if (!hasBizWritePermission(bizType)) {
            throw new AccessDeniedException("没有维护该类型附件的权限");
        }
    }

    /**
     * 当前用户是否可删除该附件：本级视图、附件归属本机构，且具备该 bizType 写权限。
     * 与 {@link #delete(Long)} 的鉴权口径完全一致，本人上传也不例外，避免前端显示按钮但点击 403。
     *
     * @param attachment 附件
     * @return 是否可删除
     */
    private boolean canDelete(PlanAttachment attachment) {
        if (support.includeChildren() || !support.currentOrgId().equals(attachment.getOrgId())) {
            return false;
        }
        return hasBizWritePermission(attachment.getBizType());
    }

    private Map<String, Object> toVO(PlanAttachment attachment, Map<Long, String> uploaderNames) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("attachmentId", attachment.getAttachmentId());
        row.put("bizType", attachment.getBizType());
        row.put("bizId", attachment.getBizId());
        row.put("category", attachment.getCategory());
        row.put("fileName", attachment.getFileName());
        row.put("fileSize", attachment.getFileSize());
        row.put("contentType", attachment.getContentType());
        row.put("createTime", attachment.getCreateTime() == null ? null : DT_FMT.format(attachment.getCreateTime()));
        row.put("canDelete", canDelete(attachment));
        if (attachment.getUploadedBy() != null) {
            String name = uploaderNames.get(attachment.getUploadedBy());
            row.put("uploaderName", StringUtils.hasText(name) ? name : null);
        }
        return row;
    }
}

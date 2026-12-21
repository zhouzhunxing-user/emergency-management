package com.jtzn.emergency.resource.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.file.AttachmentSecurityPolicy;
import com.jtzn.emergency.common.file.FileStorageService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.resource.entity.ResourceAttachment;
import com.jtzn.emergency.resource.entity.ResourceMaterial;
import com.jtzn.emergency.resource.entity.ResourceStockCheck;
import com.jtzn.emergency.resource.entity.ResourceStockMove;
import com.jtzn.emergency.resource.entity.ResourceTransfer;
import com.jtzn.emergency.resource.mapper.ResourceAttachmentMapper;
import com.jtzn.emergency.resource.mapper.ResourceMaterialMapper;
import com.jtzn.emergency.resource.mapper.ResourceStockCheckMapper;
import com.jtzn.emergency.resource.mapper.ResourceStockMoveMapper;
import com.jtzn.emergency.resource.mapper.ResourceTransferMapper;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 应急资源附件：物资图片、出入库审批单、盘点报告附件、调拨附件。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResourceAttachmentService {

    private static final Set<String> TYPES = Set.of("MATERIAL", "STOCK_MOVE", "CHECK", "TRANSFER");

    private final ResourceAttachmentMapper attachmentMapper;
    private final ResourceMaterialMapper materialMapper;
    private final ResourceStockMoveMapper moveMapper;
    private final ResourceStockCheckMapper checkMapper;
    private final ResourceTransferMapper transferMapper;
    private final ResourceSupport support;
    private final SysUserMapper userMapper;
    private final FileStorageService fileStorageService;

    @Value("${emergency.file.upload-dir:./uploads}")
    private String uploadDir;

    /** 单附件上限，默认 10MB */
    @Value("${emergency.file.resource-max-bytes:10485760}")
    private long maxBytes;

    public List<Map<String, Object>> list(String bizType, Long bizId) {
        assertReadableBiz(bizType, bizId);
        List<ResourceAttachment> rows = attachmentMapper.selectList(new LambdaQueryWrapper<ResourceAttachment>()
                .eq(ResourceAttachment::getBizType, bizType)
                .eq(ResourceAttachment::getBizId, bizId)
                .orderByDesc(ResourceAttachment::getAttachmentId));
        java.util.Set<Long> uploaderIds = rows.stream()
                .map(ResourceAttachment::getUploadedBy)
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());
        Map<Long, String> uploaderNames = uploaderIds.isEmpty()
                ? java.util.Collections.emptyMap()
                : userMapper.selectBatchIds(uploaderIds).stream()
                        .collect(java.util.stream.Collectors.toMap(SysUser::getUserId,
                                u -> u.getNickName() == null ? "" : u.getNickName(), (a, b) -> a));
        return rows.stream().map(item -> toVO(item, uploaderNames)).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long upload(String bizType, Long bizId, MultipartFile file) {
        support.assertLocalWrite();
        assertWritableBiz(bizType, bizId);
        assertBizWritePermission(bizType);
        if (file == null || file.isEmpty()) {
            throw new ServiceException("请选择要上传的文件");
        }
        if (file.getSize() > maxBytes) {
            throw new ServiceException("单个附件不能超过 " + (maxBytes / 1024 / 1024) + "MB");
        }
        String originalName = StringUtils.hasText(file.getOriginalFilename())
                ? Paths.get(file.getOriginalFilename()).getFileName().toString() : "附件";
        originalName = originalName.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_");
        if (originalName.length() > 120) {
            originalName = originalName.substring(originalName.length() - 120);
        }
        // 白名单与高危 MIME 校验必须在落盘之前，避免危险文件先写入磁盘再被拒绝
        AttachmentSecurityPolicy.validateUpload(originalName, file.getContentType());
        String suffix = "";
        int dot = originalName.lastIndexOf('.');
        if (dot >= 0) {
            suffix = originalName.substring(dot);
        }
        FileStorageService.StoredFile stored = fileStorageService.store(file, "resource-attachments");
        String storedName = stored.storedName();
        ResourceAttachment attachment = new ResourceAttachment();
        attachment.setOrgId(support.currentOrgId());
        attachment.setBizType(bizType);
        attachment.setBizId(bizId);
        attachment.setFileName(originalName);
        attachment.setStoredName(storedName);
        attachment.setFileSize(file.getSize());
        attachment.setContentType(file.getContentType());
        attachment.setUploadedBy(support.userId());
        try {
            attachmentMapper.insert(attachment);
        } catch (RuntimeException ex) {
            // 数据库写入失败时回收已落盘的物理文件，避免留下孤儿文件
            fileStorageService.delete("resource-attachments/" + storedName);
            throw ex;
        }
        log.info("资源附件上传：bizType={}，bizId={}，id={}", bizType, bizId, attachment.getAttachmentId());
        return attachment.getAttachmentId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long attachmentId) {
        support.assertLocalWrite();
        ResourceAttachment attachment = attachmentMapper.selectById(attachmentId);
        if (attachment == null) {
            throw new ServiceException("附件不存在");
        }
        if (!java.util.Objects.equals(support.currentOrgId(), attachment.getOrgId())) {
            throw new ServiceException("只能删除本机构上传的附件");
        }
        assertWritableBiz(attachment.getBizType(), attachment.getBizId());
        // 本人上传，或拥有该业务类型的管理/审批权限即可删除，避免跨岗位误删他人凭证
        boolean manageable = hasAnyPermission(managePermissions(attachment.getBizType()));
        if (!manageable && !support.userId().equals(attachment.getUploadedBy())) {
            throw new ServiceException("只能删除本人上传的附件");
        }
        attachmentMapper.deleteById(attachmentId);
        fileStorageService.delete("resource-attachments/" + attachment.getStoredName());
    }

    public ResponseEntity<Resource> download(Long attachmentId) {
        ResourceAttachment attachment = attachmentMapper.selectById(attachmentId);
        if (attachment == null) {
            throw new ServiceException("附件不存在");
        }
        assertReadableBiz(attachment.getBizType(), attachment.getBizId());
        Path file = fileStorageService.load("resource-attachments/" + attachment.getStoredName());
        try {
            InputStream inputStream = Files.newInputStream(file);
            // 不再透传数据库里的客户端 contentType：按扩展名映射安全类型 + 防嗅探头
            return AttachmentSecurityPolicy.applyDownloadHeaders(ResponseEntity.ok(), attachment.getFileName())
                    .body(new InputStreamResource(inputStream));
        } catch (IOException ex) {
            throw new ServiceException("附件读取失败");
        }
    }

    private void assertReadableBiz(String bizType, Long bizId) {
        assertBizInOrgs(bizType, bizId, support.readableOrgIds(), "业务单据不存在或不在当前范围");
    }

    private void assertWritableBiz(String bizType, Long bizId) {
        assertBizInOrgs(bizType, bizId, Set.of(support.currentOrgId()), "仅本级单据允许上传或删除附件");
        assertBizEditable(bizType, bizId);
    }

    /**
     * 业务单据进入终态后禁止再增删附件，避免已验收/已调账/已签收凭证被事后替换。
     */
    private void assertBizEditable(String bizType, Long bizId) {
        switch (bizType) {
            case "STOCK_MOVE" -> {
                ResourceStockMove move = moveMapper.selectById(bizId);
                if (move != null && Set.of("ACCEPTED", "REJECTED", "CANCELLED").contains(move.getStatus())) {
                    throw new ServiceException("已验收、已驳回或已取消的出入库单不能增删附件");
                }
            }
            case "CHECK" -> {
                ResourceStockCheck check = checkMapper.selectById(bizId);
                if (check != null && Set.of("ADJUSTED", "REJECTED", "CANCELLED").contains(check.getStatus())) {
                    throw new ServiceException("已调账、已驳回或已取消的盘点单不能增删附件");
                }
            }
            case "TRANSFER" -> {
                ResourceTransfer transfer = transferMapper.selectById(bizId);
                if (transfer != null
                        && Set.of("SIGNED", "RETURNED", "REJECTED", "CANCELLED").contains(transfer.getStatus())) {
                    throw new ServiceException("已签收、已归还、已驳回或已取消的调拨单不能增删附件");
                }
            }
            default -> {
                // MATERIAL 等无终态单据不拦截
            }
        }
    }

    /**
     * 按业务类型细粒度校验上传权限：物资图片需物资维护权、出入库单需出入库权、盘点需盘点权、调拨需调拨权。
     */
    private void assertBizWritePermission(String bizType) {
        if (!hasAnyPermission(writePermissions(bizType))) {
            throw new org.springframework.security.access.AccessDeniedException("没有该业务单据的附件维护权限");
        }
    }

    private Set<String> writePermissions(String bizType) {
        return switch (bizType) {
            case "MATERIAL" -> Set.of("resource:material:create", "resource:material:edit");
            case "STOCK_MOVE" -> Set.of("resource:stock:in", "resource:stock:out", "resource:stock:approve");
            case "CHECK" -> Set.of("resource:check:create", "resource:check:approve");
            default -> Set.of("resource:transfer:create", "resource:transfer:approve", "resource:transfer:sign");
        };
    }

    private Set<String> managePermissions(String bizType) {
        return switch (bizType) {
            case "MATERIAL" -> Set.of("resource:material:edit");
            case "STOCK_MOVE" -> Set.of("resource:stock:approve");
            case "CHECK" -> Set.of("resource:check:approve");
            default -> Set.of("resource:transfer:approve");
        };
    }

    private boolean hasAnyPermission(Set<String> permissions) {
        return permissions.stream().anyMatch(support::hasPermission);
    }

    private void assertBizInOrgs(String bizType, Long bizId, Set<Long> orgIds, String errorMsg) {
        if (!TYPES.contains(bizType)) {
            throw new ServiceException("附件业务类型不支持");
        }
        if (bizId == null) {
            throw new ServiceException("附件业务ID不能为空");
        }
        boolean exists = switch (bizType) {
            case "MATERIAL" -> {
                ResourceMaterial material = materialMapper.selectById(bizId);
                yield material != null && orgIds.contains(material.getOrgId());
            }
            case "STOCK_MOVE" -> {
                ResourceStockMove move = moveMapper.selectById(bizId);
                yield move != null && orgIds.contains(move.getOrgId());
            }
            case "CHECK" -> {
                ResourceStockCheck check = checkMapper.selectById(bizId);
                yield check != null && orgIds.contains(check.getOrgId());
            }
            default -> {
                ResourceTransfer transfer = transferMapper.selectById(bizId);
                yield transfer != null && (orgIds.contains(transfer.getOrgId())
                        || orgIds.contains(transfer.getToOrgId()));
            }
        };
        if (!exists) {
            throw new ServiceException(errorMsg);
        }
    }

    private Map<String, Object> toVO(ResourceAttachment attachment, Map<Long, String> uploaderNames) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("attachmentId", attachment.getAttachmentId());
        row.put("bizType", attachment.getBizType());
        row.put("bizId", attachment.getBizId());
        row.put("fileName", attachment.getFileName());
        row.put("fileSize", attachment.getFileSize());
        row.put("contentType", attachment.getContentType());
        row.put("createTime", attachment.getCreateTime() == null ? null
                : attachment.getCreateTime().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        if (attachment.getUploadedBy() != null) {
            String name = uploaderNames.get(attachment.getUploadedBy());
            row.put("uploaderName", StringUtils.hasText(name) ? name : null);
        }
        row.put("canDelete", canDelete(attachment));
        return row;
    }

    /** 前端删除按钮显隐：本级视图下本人上传，或拥有该业务类型的管理/审批权限。 */
    private boolean canDelete(ResourceAttachment attachment) {
        if (support.includeChildren()) {
            return false;
        }
        if (!java.util.Objects.equals(support.currentOrgId(), attachment.getOrgId())) {
            return false;
        }
        if (!isBizEditable(attachment.getBizType(), attachment.getBizId())) {
            return false;
        }
        boolean self = attachment.getUploadedBy() != null
                && attachment.getUploadedBy().equals(support.userId());
        return self || hasAnyPermission(managePermissions(attachment.getBizType()));
    }

    /**
     * 业务单据是否仍处于可增删附件状态。
     */
    private boolean isBizEditable(String bizType, Long bizId) {
        return switch (bizType) {
            case "STOCK_MOVE" -> {
                ResourceStockMove move = moveMapper.selectById(bizId);
                yield move == null || !Set.of("ACCEPTED", "REJECTED", "CANCELLED").contains(move.getStatus());
            }
            case "CHECK" -> {
                ResourceStockCheck check = checkMapper.selectById(bizId);
                yield check == null || !Set.of("ADJUSTED", "REJECTED", "CANCELLED").contains(check.getStatus());
            }
            case "TRANSFER" -> {
                ResourceTransfer transfer = transferMapper.selectById(bizId);
                yield transfer == null
                        || !Set.of("SIGNED", "RETURNED", "REJECTED", "CANCELLED").contains(transfer.getStatus());
            }
            default -> true;
        };
    }

    private Path root() {
        return Paths.get(uploadDir, "resource-attachments").toAbsolutePath().normalize();
    }
}

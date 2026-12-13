package com.jtzn.emergency.common.attachment.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.attachment.AttachmentAccessPolicy;
import com.jtzn.emergency.common.attachment.AttachmentBizType;
import com.jtzn.emergency.common.attachment.entity.Attachment;
import com.jtzn.emergency.common.attachment.mapper.AttachmentMapper;
import com.jtzn.emergency.common.attachment.pojo.AttachmentVO;
import com.jtzn.emergency.common.file.AttachmentSecurityPolicy;
import com.jtzn.emergency.common.file.FileStorageService;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 统一附件服务：评估、事件、报告、知识文献等新模块共用。
 * <p>
 * 访问校验通过 {@link AttachmentAccessPolicy} SPI 下放到各业务模块，
 * 本类只负责通用存储、查询与清理，<b>不再反向依赖任何业务模块 Mapper</b>。
 */
@Slf4j
@Service("commonAttachmentService")
@RequiredArgsConstructor
public class AttachmentService {

    private final AttachmentMapper attachmentMapper;
    private final FileStorageService fileStorageService;
    private final BizScope bizScope;
    private final SysUserMapper userMapper;
    private final List<AttachmentAccessPolicy> policies;

    /**
     * 按业务类型取访问策略，未登记策略的类型按「仅本机构可读」兜底。
     *
     * @return 业务类型 → 策略
     */
    /**
     * 宽容解析历史数据里的业务类型：未知类型返回 null，走「仅本机构」兜底，
     * 避免历史脏数据让下载/删除直接 500。
     *
     * @param code 业务类型编码
     * @return 已登记类型，未知返回 null
     */
    private AttachmentBizType resolveTypeOrNull(String code) {
        try {
            return AttachmentBizType.of(code);
        } catch (ServiceException ex) {
            return null;
        }
    }

    private Map<AttachmentBizType, AttachmentAccessPolicy> policyMap() {
        Map<AttachmentBizType, AttachmentAccessPolicy> map = new EnumMap<>(AttachmentBizType.class);
        for (AttachmentAccessPolicy policy : policies) {
            map.put(policy.bizType(), policy);
        }
        return map;
    }

    /**
     * 查询某业务对象的附件。
     *
     * @param bizType 业务类型
     * @param bizId   业务对象ID
     * @return 附件列表
     */
    public List<AttachmentVO> list(String bizType, Long bizId) {
        AttachmentBizType type = AttachmentBizType.of(bizType);
        if (bizId == null) {
            throw new ServiceException("业务对象ID不能为空");
        }
        AttachmentAccessPolicy policy = policyMap().get(type);
        if (policy != null) {
            policy.assertReadable(bizId);
        }
        List<Attachment> rows = attachmentMapper.selectList(new LambdaQueryWrapper<Attachment>()
                .eq(Attachment::getBizType, type.name())
                .eq(Attachment::getBizId, bizId)
                .orderByAsc(Attachment::getAttachmentId));
        if (policy != null && policy.allowCrossOrgList()) {
            // 已由业务校验放行跨机构（如已发布并对外共享的知识文献），不能再按可读机构二次过滤
            return rows.stream().map(this::toVO).toList();
        }
        List<Long> readable = bizScope.readableOrgIds();
        return rows.stream()
                .filter(row -> readable == null || readable.contains(row.getOrgId()))
                .map(this::toVO)
                .toList();
    }

    /**
     * 上传附件，含下级视图下拒绝。
     *
     * @param bizType  业务类型
     * @param bizId    业务对象ID
     * @param category 附件分类，可空
     * @param file     文件
     * @return 附件ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long upload(String bizType, Long bizId, String category, MultipartFile file) {
        AttachmentBizType type = AttachmentBizType.of(bizType);
        if (bizId == null) {
            throw new ServiceException("业务对象ID不能为空");
        }
        bizScope.assertLocalWrite();
        AttachmentAccessPolicy policy = policyMap().get(type);
        if (policy != null) {
            policy.assertWritable(bizId);
        }
        Long orgId = bizScope.currentOrgId();
        FileStorageService.StoredFile stored = fileStorageService.store(file, type.name());
        Attachment attachment = new Attachment();
        attachment.setOrgId(orgId);
        attachment.setBizType(type.name());
        attachment.setBizId(bizId);
        attachment.setFileName(stored.originalName());
        attachment.setStoredName(stored.storedName());
        attachment.setFilePath(stored.relativePath());
        attachment.setFileSize(stored.size());
        attachment.setContentType(stored.contentType());
        attachment.setCategory(StringUtils.hasText(category) ? category.trim() : null);
        attachment.setUploadUserId(bizScope.userId());
        attachment.setUploadUserName(userName(bizScope.userId()));
        try {
            attachmentMapper.insert(attachment);
        } catch (RuntimeException ex) {
            fileStorageService.delete(stored.relativePath());
            throw ex;
        }
        log.info("附件上传：bizType={}，bizId={}，id={}", type.name(), bizId, attachment.getAttachmentId());
        return attachment.getAttachmentId();
    }

    /**
     * 下载附件。
     *
     * @param attachmentId 附件ID
     * @return 文件响应
     */
    public ResponseEntity<Resource> download(Long attachmentId) {
        Attachment attachment = requireAttachment(attachmentId);
        AttachmentBizType type = resolveTypeOrNull(attachment.getBizType());
        AttachmentAccessPolicy policy = type == null ? null : policyMap().get(type);
        if (policy != null) {
            policy.assertReadable(attachment.getBizId());
        } else if (!bizScope.readableOrgIds().contains(attachment.getOrgId())) {
            throw new AccessDeniedException("附件不存在或不在当前范围");
        }
        Path file = fileStorageService.load(attachment.getFilePath());
        try {
            InputStream inputStream = java.nio.file.Files.newInputStream(file);
            // 不再透传数据库里的客户端 contentType：按扩展名映射安全类型 + 防嗅探头
            return AttachmentSecurityPolicy.applyDownloadHeaders(ResponseEntity.ok(), attachment.getFileName())
                    .body(new InputStreamResource(inputStream));
        } catch (IOException ex) {
            log.error("附件读取失败：id={}", attachmentId, ex);
            throw new ServiceException("附件读取失败");
        }
    }

    /**
     * 删除附件：业务策略优先，其余类型仅上传人本人可删。
     *
     * @param attachmentId 附件ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long attachmentId) {
        Attachment attachment = requireAttachment(attachmentId);
        if (!bizScope.readableOrgIds().contains(attachment.getOrgId())) {
            throw new AccessDeniedException("附件不存在或不在当前范围");
        }
        bizScope.assertLocalWrite();
        AttachmentBizType type = resolveTypeOrNull(attachment.getBizType());
        AttachmentAccessPolicy policy = type == null ? null : policyMap().get(type);
        if (policy != null) {
            policy.assertDeletable(attachment.getBizId(), attachment.getOrgId(), attachment.getUploadUserId());
        } else if (!Objects.equals(bizScope.userId(), attachment.getUploadUserId())) {
            // 其它业务类型：仅限本人上传，业务管理员不再有跨用户兜底删除权
            throw new AccessDeniedException("只能删除本人上传的附件");
        }
        attachmentMapper.deleteById(attachmentId);
        fileStorageService.delete(attachment.getFilePath());
        log.info("附件删除：id={}，bizType={}，bizId={}", attachmentId, attachment.getBizType(), attachment.getBizId());
    }

    /**
     * 按业务对象清理全部统一附件（主业务删除时级联清理）。
     *
     * @param bizType 业务类型
     * @param bizId   业务对象ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteByBiz(String bizType, Long bizId) {
        AttachmentBizType type = AttachmentBizType.of(bizType);
        if (bizId == null) {
            return;
        }
        List<Attachment> rows = attachmentMapper.selectList(new LambdaQueryWrapper<Attachment>()
                .eq(Attachment::getBizType, type.name())
                .eq(Attachment::getBizId, bizId));
        for (Attachment row : rows) {
            attachmentMapper.deleteById(row.getAttachmentId());
            fileStorageService.delete(row.getFilePath());
        }
    }

    /**
     * 查询附件，不存在时抛出业务异常。
     *
     * @param attachmentId 附件ID
     * @return 附件
     */
    private Attachment requireAttachment(Long attachmentId) {
        Attachment attachment = attachmentMapper.selectById(attachmentId);
        if (attachment == null) {
            throw new ServiceException("附件不存在");
        }
        return attachment;
    }

    /**
     * 上传人姓名。
     *
     * @param userId 用户ID
     * @return 姓名
     */
    private String userName(Long userId) {
        SysUser user = userMapper.selectById(userId);
        return user == null ? "系统" : user.getNickName();
    }

    /**
     * 实体转展示对象。
     *
     * @param attachment 附件
     * @return 展示对象
     */
    private AttachmentVO toVO(Attachment attachment) {
        AttachmentVO vo = new AttachmentVO();
        vo.setAttachmentId(attachment.getAttachmentId());
        vo.setBizType(attachment.getBizType());
        vo.setBizId(attachment.getBizId());
        vo.setFileName(attachment.getFileName());
        vo.setFileSize(attachment.getFileSize());
        vo.setContentType(attachment.getContentType());
        vo.setCategory(attachment.getCategory());
        vo.setUploadUserId(attachment.getUploadUserId());
        vo.setUploadUserName(attachment.getUploadUserName());
        vo.setCreateTime(attachment.getCreateTime());
        return vo;
    }
}

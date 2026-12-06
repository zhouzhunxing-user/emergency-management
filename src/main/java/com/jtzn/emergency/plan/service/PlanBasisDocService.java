package com.jtzn.emergency.plan.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanBasisDoc;
import com.jtzn.emergency.plan.entity.PlanDoc;
import com.jtzn.emergency.plan.mapper.PlanBasisDocMapper;
import com.jtzn.emergency.plan.mapper.PlanDocMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Objects;

/**
 * 预案参考文件：上级预案、指导意见与管理办法。
 */
@Service
@RequiredArgsConstructor
public class PlanBasisDocService {

    private final PlanBasisDocMapper docMapper;
    private final PlanDocMapper planDocMapper;
    private final PlanSupport support;
    private final PlanAttachmentService attachmentService;

    public List<PlanBasisDoc> list(String keyword, String status) {
        String key = keyword == null ? "" : keyword.strip();
        return docMapper.selectList(new LambdaQueryWrapper<PlanBasisDoc>()
                        .in(PlanBasisDoc::getOrgId, support.visibleRefOrgIds())
                        .eq(StringUtils.hasText(status), PlanBasisDoc::getStatus, status)
                        .orderByDesc(PlanBasisDoc::getIssuedAt)
                        .orderByDesc(PlanBasisDoc::getDocId)).stream()
                .filter(item -> key.isEmpty() || contains(item.getTitle(), key) || contains(item.getIssuer(), key)
                        || contains(item.getDocNo(), key))
                .toList();
    }

    public PlanBasisDoc detail(Long id) {
        PlanBasisDoc doc = docMapper.selectById(id);
        if (doc == null || !support.visibleRefOrgIds().contains(doc.getOrgId())) {
            throw new ServiceException("参考文件不存在或无权查看");
        }
        return doc;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(PlanBasisDoc request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getTitle())) {
            throw new ServiceException("文件名称不能为空");
        }
        request.setStatus(StringUtils.hasText(request.getStatus()) ? request.getStatus() : "CURRENT");
        if (request.getDocId() == null) {
            request.setOrgId(support.currentOrgId());
            docMapper.insert(request);
            return request.getDocId();
        }
        PlanBasisDoc entity = docMapper.selectById(request.getDocId());
        if (entity == null || !Objects.equals(support.currentOrgId(), entity.getOrgId())) {
            throw new ServiceException("只能维护本机构的参考文件");
        }
        request.setOrgId(entity.getOrgId());
        // 显式 set 保证清空可选字段能落库
        docMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<PlanBasisDoc>()
                .eq(PlanBasisDoc::getDocId, entity.getDocId())
                .set(PlanBasisDoc::getTitle, request.getTitle())
                .set(PlanBasisDoc::getDocNo, request.getDocNo())
                .set(PlanBasisDoc::getCategory, request.getCategory())
                .set(PlanBasisDoc::getIssuer, request.getIssuer())
                .set(PlanBasisDoc::getDocVersion, request.getDocVersion())
                .set(PlanBasisDoc::getIssuedAt, request.getIssuedAt())
                .set(PlanBasisDoc::getStatus, request.getStatus())
                .set(PlanBasisDoc::getSummary, request.getSummary())
                .set(PlanBasisDoc::getFileName, request.getFileName()));
        return entity.getDocId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        support.assertLocalWrite();
        PlanBasisDoc entity = docMapper.selectById(id);
        if (entity == null || !Objects.equals(support.currentOrgId(), entity.getOrgId())) {
            throw new ServiceException("只能删除本机构的参考文件");
        }
        String idText = String.valueOf(id);
        boolean referenced = planDocMapper.selectList(new LambdaQueryWrapper<PlanDoc>()
                        .isNotNull(PlanDoc::getBasisDocIds)
                        .ne(PlanDoc::getBasisDocIds, ""))
                .stream()
                .anyMatch(plan -> support.split(plan.getBasisDocIds()).contains(idText));
        if (referenced) {
            throw new ServiceException("该参考文件已被应急预案引用为编制依据，不能删除");
        }
        docMapper.deleteById(id);
        // 级联清理参考文件附件，避免磁盘与附件表留孤儿
        attachmentService.deleteByBiz("BASIS_DOC", id);
    }

    /**
     * 按ID批量查询，供预案详情展示编制依据。
     */
    public List<PlanBasisDoc> byIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return docMapper.selectBatchIds(ids);
    }

    private boolean contains(String source, String key) {
        return source != null && source.contains(key);
    }
}

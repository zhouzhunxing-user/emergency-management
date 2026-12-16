package com.jtzn.emergency.visualization.service;

import com.jtzn.emergency.common.attachment.AttachmentAccessPolicy;
import com.jtzn.emergency.common.attachment.AttachmentBizType;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.visualization.entity.Report;
import com.jtzn.emergency.visualization.mapper.ReportMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

/**
 * 报告附件访问策略：报告或评估读权限可读，报告写权限且草稿态可写。
 */
@Component
@RequiredArgsConstructor
public class ReportAttachmentPolicy implements AttachmentAccessPolicy {

    /** 报告读权限：报告中心或任一评估页面均可查看报告附件 */
    private static final List<String> REPORT_READ_PERMISSIONS = List.of(
            "visual:report:list", "emg:visual:report:list", "eval:task:view",
            "eval:report:generate", "emg:evaluation:overview:list", "emg:evaluation:system:list",
            "emg:evaluation:capability:list", "emg:evaluation:plan:list",
            "emg:evaluation:effect:list", "emg:evaluation:loss:list");
    /** 报告写/删权限：报告编辑、原件上传或评估报告生成 */
    private static final List<String> REPORT_WRITE_PERMISSIONS = List.of(
            "visual:report:edit", "visual:report:upload", "eval:report:generate");

    private final ReportMapper reportMapper;
    private final BizScope bizScope;

    @Override
    public AttachmentBizType bizType() {
        return AttachmentBizType.REPORT;
    }

    @Override
    public void assertReadable(Long reportId) {
        if (!hasAnyAuthority(REPORT_READ_PERMISSIONS)) {
            throw new AccessDeniedException("没有查看报告附件的权限");
        }
        Report report = requireReport(reportId);
        if (!bizScope.readableOrgIds().contains(report.getOrgId())) {
            throw new AccessDeniedException("报告不存在或不在当前范围");
        }
    }

    @Override
    public void assertWritable(Long reportId) {
        bizScope.assertLocalWrite();
        if (!hasAnyAuthority(REPORT_WRITE_PERMISSIONS)) {
            throw new AccessDeniedException("没有维护报告附件的权限");
        }
        Report report = requireReport(reportId);
        if (!Objects.equals(bizScope.currentOrgId(), report.getOrgId())) {
            throw new AccessDeniedException("只能维护本机构报告的附件");
        }
        if (!"DRAFT".equals(report.getStatus())) {
            throw new ServiceException("报告已确认或已归档，不能增删附件，请先撤回为草稿");
        }
    }

    @Override
    public void assertDeletable(Long bizId, Long attachmentOrgId, Long uploadUserId) {
        // 报告附件按报告读写权限 + 本机构 + 草稿态判定，彻底移除平台管理员兜底
        assertWritable(bizId);
        if (!Objects.equals(bizScope.currentOrgId(), attachmentOrgId)) {
            throw new AccessDeniedException("只能删除本机构报告的附件");
        }
    }

    private Report requireReport(Long reportId) {
        Report report = reportId == null ? null : reportMapper.selectById(reportId);
        if (report == null) {
            throw new ServiceException("报告不存在或不在当前范围");
        }
        return report;
    }

    private boolean hasAnyAuthority(List<String> permissions) {
        for (String permission : permissions) {
            if (SecurityUtils.hasAuthority(permission)) {
                return true;
            }
        }
        return false;
    }
}

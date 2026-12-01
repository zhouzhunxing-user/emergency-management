package com.jtzn.emergency.system.log;

import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.service.SysOperationLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 显式操作留痕记录器，供无法通过路由推导的导出等场景调用。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OperationLogRecorder {

    private final SysOperationLogService operationLogService;
    private final SysUserMapper userMapper;
    private final SysOrgMapper orgMapper;
    private final ObjectProvider<ShiftSnapshotProvider> shiftSnapshotProvider;

    /**
     * 记录一条操作日志。
     *
     * @param module     模块
     * @param action     动作
     * @param objectType 对象类型
     * @param summary    摘要
     */
    public void record(String module, String action, String objectType, String summary) {
        try {
            OperationLogEntry entry = new OperationLogEntry();
            Long userId = SecurityUtils.getCurrentUserId().orElse(null);
            Long orgId = SecurityUtils.getCurrentOrgId().orElse(null);
            entry.setOperatorId(userId);
            entry.setOrgId(orgId);
            if (userId != null) {
                SysUser user = userMapper.selectById(userId);
                entry.setOperatorName(user == null ? null : user.getNickName());
            }
            if (orgId != null) {
                SysOrg org = orgMapper.selectById(orgId);
                entry.setOrgName(org == null ? null : org.getOrgName());
                ShiftSnapshotProvider provider = shiftSnapshotProvider.getIfAvailable();
                entry.setShiftName(provider == null ? null : provider.currentShiftName(orgId));
            }
            entry.setModule(module);
            entry.setAction(action);
            entry.setObjectType(objectType);
            entry.setSummary(OperationLogSupport.abbreviate(summary, 500));
            entry.setResult(1);
            OperationLogSupport.fillRequestInfo(entry);
            operationLogService.record(entry);
        } catch (Exception e) {
            log.error("写入审计日志失败：{}", e.getMessage(), e);
        }
    }
}

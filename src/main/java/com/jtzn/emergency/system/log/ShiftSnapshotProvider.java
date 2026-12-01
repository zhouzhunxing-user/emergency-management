package com.jtzn.emergency.system.log;

/**
 * 当前班次快照提供者，由值守模块实现，避免系统模块反向依赖业务模块。
 */
public interface ShiftSnapshotProvider {

    /**
     * 获取指定机构当前时刻所属班次名称。
     *
     * @param orgId 机构ID
     * @return 班次名称，未匹配到时返回 null
     */
    String currentShiftName(Long orgId);
}

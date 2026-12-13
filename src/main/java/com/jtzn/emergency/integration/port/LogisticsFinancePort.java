package com.jtzn.emergency.integration.port;

import com.jtzn.emergency.integration.pojo.PortResult;

import java.math.BigDecimal;

/**
 * 外部物流与财务标准可插拔端口。
 * <p>
 * 当前无真实物流/财务平台，默认实现为 {@code LogisticsFinanceMockPort}：如实写
 * {@code emg_integration_outbound_log} 模拟同步结果，<b>不阻断主流程、保持手工填报</b>。
 * 将来对接真实平台时只需新增一个实现类并切换配置，业务代码零改动。
 */
public interface LogisticsFinancePort {

    /**
     * 同步一次物资调拨出库到物流/财务系统。
     *
     * @param command 调拨同步参数
     * @return 调用结果
     */
    PortResult syncTransfer(TransferSyncCommand command);

    /**
     * 同步一条成本填报到财务系统。
     *
     * @param command 成本同步参数
     * @return 调用结果
     */
    PortResult syncCost(CostSyncCommand command);

    /**
     * 调拨同步参数（领域无关快照，避免端口反向依赖资源模块实体）。
     *
     * @param orgId         业务机构
     * @param transferId    调拨单ID
     * @param transferNo    调拨单号
     * @param materialName  物资名称
     * @param quantity      数量
     * @param unit          单位
     * @param fromOrgName   调出单位
     * @param toOrgName     调入单位
     * @param logisticsNote 物流说明
     * @param cost          成本金额
     */
    record TransferSyncCommand(Long orgId, Long transferId, String transferNo, String materialName,
                               BigDecimal quantity, String unit, String fromOrgName, String toOrgName,
                               String logisticsNote, BigDecimal cost) {
    }

    /**
     * 成本同步参数。
     *
     * @param orgId    业务机构
     * @param bizType  业务类型
     * @param bizId    业务ID
     * @param bizNo    业务单号
     * @param category 成本科目
     * @param amount   金额
     * @param note     说明
     */
    record CostSyncCommand(Long orgId, String bizType, Long bizId, String bizNo, String category,
                           BigDecimal amount, String note) {
    }
}

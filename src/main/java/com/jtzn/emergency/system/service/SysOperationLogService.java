package com.jtzn.emergency.system.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.jtzn.emergency.system.log.OperationLogEntry;
import com.jtzn.emergency.system.pojo.request.OperationLogQueryRequest;
import com.jtzn.emergency.system.pojo.response.OperationLogVO;

import java.util.List;

/**
 * 审计日志服务。
 */
public interface SysOperationLogService {

    /**
     * 分页查询审计日志。
     *
     * @param param 查询参数
     * @return 分页结果
     */
    IPage<OperationLogVO> page(OperationLogQueryRequest param);

    /**
     * 按当前筛选条件导出日志。
     *
     * @param param 查询参数
     * @param limit 最大导出条数
     * @return 日志列表
     */
    List<OperationLogVO> listForExport(OperationLogQueryRequest param, int limit);

    /**
     * 统计可归档条数。
     *
     * @param beforeDays 保留天数，早于该天数的日志可归档
     * @return 可归档条数
     */
    long countArchivable(int beforeDays);

    /**
     * 归档到期日志，归档后从默认列表隐藏。
     *
     * @param beforeDays 保留天数
     * @return 实际归档条数
     */
    int archive(int beforeDays);

    /**
     * 写入一条操作日志。
     *
     * @param entry 日志内容
     */
    void record(OperationLogEntry entry);
}

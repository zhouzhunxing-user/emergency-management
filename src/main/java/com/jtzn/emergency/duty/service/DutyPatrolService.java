package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.duty.entity.DutyPatrolReviewLog;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolReviewRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyPatrolCameraVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyPatrolStatsVO;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolAssignRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolCompleteRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolCreateRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolQueryRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyPatrolReportRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyPatrolTaskVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordVO;

import java.util.List;

/**
 * 日常巡查服务接口
 */
public interface DutyPatrolService {

    /**
     * 查询当前单位的巡查任务
     *
     * @param param 查询参数
     * @return 巡查任务列表
     */
    List<DutyPatrolTaskVO> list(DutyPatrolQueryRequest param);

    /**
     * 新建巡查任务
     *
     * @param request 新建参数
     * @return 巡查任务
     */
    DutyPatrolTaskVO create(DutyPatrolCreateRequest request);

    /**
     * 分配巡查任务责任人
     *
     * @param taskId  任务ID
     * @param request 分配参数
     * @return 巡查任务
     */
    DutyPatrolTaskVO assign(Long taskId, DutyPatrolAssignRequest request);

    /**
     * 上报巡查异常并同步生成信息记录
     *
     * @param taskId  巡查任务ID
     * @param request 上报参数
     * @return 台账记录
     */
    DutyRecordVO report(Long taskId, DutyPatrolReportRequest request);
    /** 完成无异常巡查，不生成信息台账。 */
    List<DutyPatrolCameraVO> cameras();

    List<DutyPatrolReviewLog> reviewHistory(Long taskId);

    /**
     * 巡查统计。
     *
     * @return 统计结果
     */
    DutyPatrolStatsVO stats();

    DutyPatrolTaskVO review(Long taskId, DutyPatrolReviewRequest request);

    DutyPatrolTaskVO complete(Long taskId, DutyPatrolCompleteRequest request);
}

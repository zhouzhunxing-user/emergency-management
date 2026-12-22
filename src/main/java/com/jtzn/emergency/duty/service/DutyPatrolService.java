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
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyPatrolAttachmentVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyPatrolTaskVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordVO;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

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

    /**
     * 可读机构范围内的现场巡查标准点位。
     *
     * @return 标准点位列表
     */
    List<com.jtzn.emergency.duty.entity.DutyPatrolPoint> points();

    /**
     * 新增或修改本机构标准巡查点位。
     *
     * @param pointId 点位ID，新增为空
     * @param request 点位信息
     * @return 保存后的点位
     */
    com.jtzn.emergency.duty.entity.DutyPatrolPoint savePoint(
            Long pointId, com.jtzn.emergency.duty.entity.DutyPatrolPoint request);

    /**
     * 逻辑删除本机构标准巡查点位。
     *
     * @param pointId 点位ID
     */
    void deletePoint(Long pointId);

    /**
     * 新增或修改本机构视频巡查点位。
     *
     * @param cameraId 视频点位ID，新增为空
     * @param request  点位信息
     * @return 保存后的视频点位
     */
    com.jtzn.emergency.duty.entity.DutyPatrolCamera saveCamera(
            Long cameraId, com.jtzn.emergency.duty.entity.DutyPatrolCamera request);

    /**
     * 逻辑删除本机构视频巡查点位，并释放点位编号。
     *
     * @param cameraId 视频点位ID
     */
    void deleteCamera(Long cameraId);

    List<DutyPatrolReviewLog> reviewHistory(Long taskId);

    /**
     * 巡查统计。
     *
     * @return 统计结果
     */
    DutyPatrolStatsVO stats();

    DutyPatrolTaskVO review(Long taskId, DutyPatrolReviewRequest request);

    DutyPatrolTaskVO complete(Long taskId, DutyPatrolCompleteRequest request);

    /**
     * 查询巡查任务现场照片。
     *
     * @param taskId 巡查任务ID
     * @return 照片列表
     */
    List<DutyPatrolAttachmentVO> attachments(Long taskId);

    /**
     * 上传巡查现场照片。
     *
     * @param taskId 巡查任务ID
     * @param file   图片文件
     * @return 附件ID
     */
    Long uploadAttachment(Long taskId, MultipartFile file);

    /**
     * 下载巡查现场照片。
     *
     * @param attachmentId 附件ID
     * @return 文件流
     */
    ResponseEntity<Resource> downloadAttachment(Long attachmentId);

    /**
     * 逻辑删除巡查任务。
     *
     * @param taskId 巡查任务ID
     */
    void delete(Long taskId);
}

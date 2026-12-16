package com.jtzn.emergency.duty.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordAddRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordAssignRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordEditRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordFocusRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordLinkEventRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordProcessRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordReviewRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordQueryRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordSourceCommand;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordAttachmentVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordSummaryVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordTypeCountVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordVO;
import com.jtzn.emergency.system.pojo.response.UserOption;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 信息记录服务接口
 */
public interface DutyRecordService extends IService<DutyRecord> {

    /**
     * 手工登记
     *
     * @param param 新增参数
     * @return 新建记录
     */
    DutyRecordVO add(DutyRecordAddRequest param);

    /**
     * 编辑
     *
     * @param param 编辑参数
     */
    void edit(DutyRecordEditRequest param);

    /**
     * 删除
     *
     * @param id 主键ID
     */
    void deleteById(Long id);

    /**
     * 根据ID查询详情
     *
     * @param id 主键ID
     * @return 信息记录响应
     */
    DutyRecordVO findById(Long id);

    /**
     * 分页查询
     *
     * @param param 查询参数
     * @return 分页响应
     */
    IPage<DutyRecordVO> page(DutyRecordQueryRequest param);

    /**
     * 列表查询
     *
     * @param param 查询参数
     * @return 列表响应
     */
    List<DutyRecordVO> list(DutyRecordQueryRequest param);

    /**
     * 顶部统计
     *
     * @param date 统计日期
     * @return 统计结果
     */
    DutyRecordSummaryVO summary(LocalDate date);

    /**
     * 按类型统计当前可见范围的事项数量
     *
     * @return 类型计数
     */
    DutyRecordTypeCountVO typeCounts();

    /**
     * 处理事项
     *
     * @param param 处理参数
     */
    void process(DutyRecordProcessRequest param);

    /** 复核已办结事项；不通过时退回责任人整改。 */
    void review(DutyRecordReviewRequest param);

    /**
     * 转派事项
     *
     * @param param 转派参数
     */
    void assign(DutyRecordAssignRequest param);

    /**
     * 内部转派：调用方已完成业务侧鉴权（如交接班接班指派），跳过信息记录转派权限二次校验。
     *
     * @param recordId   事项ID
     * @param assigneeId 责任人ID
     * @param remark     转派说明
     */
    void assignInternal(Long recordId, Long assigneeId, String remark);

    /**
     * 标记或取消重点关注
     *
     * @param param 关注参数
     */
    void focus(DutyRecordFocusRequest param);

    /**
     * 归档事项
     *
     * @param id 主键ID
     */
    void archive(Long id);

    /**
     * 通信受理、日常巡查登记后同步生成台账记录
     *
     * @param command 来源命令
     * @return 台账记录
     */
    DutyRecordVO createFromSource(DutyRecordSourceCommand command);

    /**
     * 外部系统接入（客服工单推送、语音网关事件）登记台账记录。
     * <p>
     * 与 {@link #createFromSource} 的差异：外部推送不携带 JWT 登录态，机构由入参显式指定，
     * 操作人为空时以「系统接入」留痕，且不做「含下级监管视图只读」与可读范围校验。
     *
     * @param orgId   目标机构ID，严格按此机构落库
     * @param actorId 操作人ID，系统接入时为 null
     * @param command 来源命令
     * @return 台账记录
     */
    DutyRecordVO createFromInboundSource(Long orgId, Long actorId, DutyRecordSourceCommand command);

    /**
     * 转接咨诉办结/取消联动办结关联信息记录：置为已办结、复核通过并清空整改期限。
     *
     * @param recordId 信息记录ID
     * @param remark   联动说明
     */
    void closeFromTransfer(Long recordId, String remark);

    /**
     * 关联事件：关联已有事件或登记为新事件。
     *
     * @param recordId 记录ID
     * @param request  关联参数
     */
    void linkEvent(Long recordId, DutyRecordLinkEventRequest request);

    /**
     * 上传附件
     *
     * @param file 文件
     * @return 附件响应
     */
    DutyRecordAttachmentVO uploadAttachment(MultipartFile file);

    /**
     * 下载附件
     *
     * @param attachmentId 附件ID
     * @return 文件响应
     */
    ResponseEntity<Resource> downloadAttachment(Long attachmentId);

    /**
     * 当前单位可指派人员选项
     *
     * @return 人员选项
     */
    List<UserOption> assigneeOptions();

    /**
     * 批量查询并转为 Map，空入参返回空 Map
     *
     * @param ids 主键ID列表
     * @return 主键ID与响应的映射
     */
    Map<Long, DutyRecordVO> batchQueryAsMap(List<Long> ids);
}

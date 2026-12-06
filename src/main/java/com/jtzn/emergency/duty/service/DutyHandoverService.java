package com.jtzn.emergency.duty.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverAssignRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverConfirmRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverDraftRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverItemAddRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverQueryRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverSubmitRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverAttachmentVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverTrackVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverStatsVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyPendingShiftVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyShiftContextVO;
import com.jtzn.emergency.system.pojo.response.UserOption;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 交接班服务接口。
 */
public interface DutyHandoverService {

    /**
     * 分页查询交接单
     */
    IPage<DutyHandoverVO> page(DutyHandoverQueryRequest request);

    /**
     * 分页跟踪已签字交接单的事项进展
     *
     * @param status   open/closed，空为全部
     * @param keyword  事项编号或标题
     * @param page     页码
     * @param size     每页大小
     * @return 分页结果
     */
    IPage<DutyHandoverTrackVO> tracking(String status, String keyword, int page, int size);

    /**
     * 交接单详情
     */
    DutyHandoverVO detail(Long handoverId);

    /**
     * 当前时刻的当班与下一班值班长，供前端展示并判断是否可以发起交接
     */
    DutyShiftContextVO shiftContext();

    /**
     * 发起交接：不传班次时按当前班次发起；传了日期与班次则补交该班次。
     *
     * @param request 发起参数，可为空
     * @return 交接单
     */
    DutyHandoverVO createDraft(DutyHandoverDraftRequest request);

    /**
     * 查询当前值班长已结束但还没有交班的班次。
     *
     * @return 待交班班次列表
     */
    List<DutyPendingShiftVO> pendingShifts();

    /**
     * 接班指派候选人：优先取接班班组全部成员，无法解析时回退机构内有处理权的启用用户。
     *
     * @param handoverId 交接单ID，可为空兼容旧调用
     * @return 候选人选项
     */
    List<UserOption> assigneeOptions(Long handoverId);

    /**
     * 交班补充手工事项
     */
    DutyHandoverVO addItem(Long handoverId, DutyHandoverItemAddRequest request);

    /**
     * 重新汇总本单位未闭环事项（保留手工补充事项）
     *
     * @param handoverId 交接单ID
     * @return 交接单
     */
    DutyHandoverVO resync(Long handoverId);

    /**
     * 生成交接单，进入待签字
     */
    DutyHandoverVO submit(Long handoverId, DutyHandoverSubmitRequest request);

    /** 独立主管批准后交给接班人。 */
    DutyHandoverVO approve(Long handoverId, String opinion);

    /** 审核或接班核对不通过，退回交班人补正。 */
    DutyHandoverVO returnForCorrection(Long handoverId, String opinion);

    /**
     * 交班人撤回审核中的交接单，回到草稿
     *
     * @param handoverId 交接单ID
     * @return 交接单
     */
    DutyHandoverVO withdraw(Long handoverId);

    /**
     * 接班值班长签字归档
     */
    DutyHandoverVO confirm(Long handoverId, DutyHandoverConfirmRequest request);

    /**
     * 接班指派
     *
     * @param handoverId 交接单ID
     * @param itemId     事项ID
     * @param request    指派请求
     * @return 交接单
     */
    DutyHandoverVO assignItem(Long handoverId, Long itemId, DutyHandoverAssignRequest request);

    /**
     * 手工事项标记闭环。
     *
     * @param handoverId 交接单ID
     * @param itemId     事项ID
     */
    void closeItem(Long handoverId, Long itemId);

    /**
     * 上传值班记事附件
     */
    DutyHandoverAttachmentVO uploadAttachment(Long handoverId, MultipartFile file);

    /**
     * 下载交接附件
     */
    ResponseEntity<Resource> downloadAttachment(Long attachmentId);

    /**
     * 删除草稿
     */
    void deleteDraft(Long handoverId);

    /**
     * 接班值班长候选；排班就绪时只返回下一班次值班长
     *
     * @param handoverId 交接单ID，为空时按当前时刻的下一班次解析
     * @return 候选值班长
     */
    List<UserOption> leaderCandidates(Long handoverId);

    /**
     * 交接班统计。
     *
     * @return 统计结果
     */
    DutyHandoverStatsVO stats();

    /**
     * 提交交接反馈。
     *
     * @param handoverId 交接单ID
     * @param remark     反馈内容
     * @return 详情
     */
    DutyHandoverVO feedback(Long handoverId, String remark);
}

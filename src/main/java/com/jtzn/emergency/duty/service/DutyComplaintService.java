package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.entity.DutyCall;
import com.jtzn.emergency.duty.entity.DutyComplaint;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyComplaintActionRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyComplaintDirectRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyComplaintVO;

import java.util.List;

public interface DutyComplaintService {
    void createFromCall(DutyCall call, Long actorId);
    PageResult<DutyComplaint> list(String status, String keyword, boolean mine, int page, int size);
    DutyComplaintVO.Detail detail(Long id);
    List<DutyComplaintVO.Candidate> candidates();
    DutyComplaintVO.ActionResult act(Long id, DutyComplaintActionRequest request);
    DutyComplaintVO.PublicProgress lookup(String code);

    /** 直接登记投诉工单，同事务创建来电、信息记录与投诉单。 */
    DutyComplaintVO.Detail registerDirect(DutyComplaintDirectRequest request);

    /** 模拟接收 96122 客服工单（仅 MOCK 模式）。 */
    DutyComplaintVO.Detail simulatePush();
}

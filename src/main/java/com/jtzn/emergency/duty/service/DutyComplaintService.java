package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.entity.DutyCall;
import com.jtzn.emergency.duty.entity.DutyComplaint;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyComplaintActionRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyComplaintVO;

import java.util.List;

public interface DutyComplaintService {
    void createFromCall(DutyCall call, Long actorId);
    PageResult<DutyComplaint> list(String status, String keyword, boolean mine, int page, int size);
    DutyComplaintVO.Detail detail(Long id);
    List<DutyComplaintVO.Candidate> candidates();
    DutyComplaintVO.ActionResult act(Long id, DutyComplaintActionRequest request);
    DutyComplaintVO.PublicProgress lookup(String code);
}

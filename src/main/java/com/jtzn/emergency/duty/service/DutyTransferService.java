package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.entity.DutyTransferTask;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyTransferActionRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyTransferCreateRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyTransferVO;
import java.util.List;

public interface DutyTransferService {
    PageResult<DutyTransferTask> list(String status, String keyword, boolean mine, int page, int size);
    DutyTransferVO detail(Long taskId);
    List<DutyTransferVO.Candidate> candidates();
    DutyTransferVO create(DutyTransferCreateRequest request);
    DutyTransferVO act(Long taskId, DutyTransferActionRequest request);
    void onApprovalDecision(Long orgId, Long taskId, String decision, Long operatorId, String remark);
    void delete(Long taskId);
}

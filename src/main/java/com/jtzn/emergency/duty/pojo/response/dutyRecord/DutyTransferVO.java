package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import com.jtzn.emergency.duty.entity.DutyTransferTask;
import com.jtzn.emergency.duty.entity.DutyTransferLog;
import java.util.List;

public record DutyTransferVO(DutyTransferTask task, List<DutyTransferLog> timeline) {
    public record Candidate(Long userId, String nickName) {}
}

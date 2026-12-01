package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import com.jtzn.emergency.duty.entity.DutyComplaint;
import com.jtzn.emergency.duty.entity.DutyComplaintLog;

import java.util.List;

public final class DutyComplaintVO {
    private DutyComplaintVO() {}

    public record Detail(DutyComplaint ticket, String summary, String callerName, String contactNumber,
                         String channel, String intakeMode, String receiverName, List<DutyComplaintLog> timeline) {}

    public record Candidate(Long userId, String nickName) {}

    public record ActionResult(String lookupCode) {}

    public record PublicProgress(String complaintNo, String status, String publicFeedback) {}
}

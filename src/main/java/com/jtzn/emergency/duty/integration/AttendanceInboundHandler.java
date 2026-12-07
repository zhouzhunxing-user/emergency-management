package com.jtzn.emergency.duty.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.duty.pojo.request.dutyAttendance.AttendancePushRequest;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.AttendancePushResultVO;
import com.jtzn.emergency.duty.service.DutyAttendanceService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.inbound.InboundContext;
import com.jtzn.emergency.integration.inbound.InboundHandler;
import com.jtzn.emergency.integration.pojo.IngestResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 考勤入站处理器：复用现有考勤接收逻辑，统一走接入层的同步日志。
 */
@Service
@RequiredArgsConstructor
public class AttendanceInboundHandler
        implements InboundHandler<AttendancePushRequest.AttendancePushRecord> {

    private final ObjectMapper objectMapper;
    private final DutyAttendanceService attendanceService;

    @Override
    public ExternalCapability capability() {
        return ExternalCapability.ATTENDANCE;
    }

    @Override
    public List<AttendancePushRequest.AttendancePushRecord> parse(JsonNode payload) {
        JsonNode array = payload == null ? null : payload.get("records");
        if (array == null || !array.isArray()) {
            throw new ServiceException("推送报文缺少 records 数组");
        }
        List<AttendancePushRequest.AttendancePushRecord> records = new ArrayList<>();
        for (JsonNode node : array) {
            try {
                records.add(objectMapper.treeToValue(node, AttendancePushRequest.AttendancePushRecord.class));
            } catch (Exception ex) {
                throw new ServiceException("records 中存在无法解析的考勤记录");
            }
        }
        return records;
    }

    @Override
    public IngestResult handle(List<AttendancePushRequest.AttendancePushRecord> records, InboundContext context) {
        AttendancePushRequest request = new AttendancePushRequest();
        request.setBatchNo(context.batchNo());
        request.setRecords(records);
        // 外部应用只能推送到自身绑定机构的员工考勤，严格限定 allowedOrgId
        AttendancePushResultVO vo = attendanceService.ingest(request, "EXTERNAL", context.orgId());
        IngestResult result = new IngestResult(vo.getTotal());
        result.setSuccess(vo.getSuccess());
        if (vo.getFailed() > 0) {
            result.markFail(vo.getMessage());
        }
        return result;
    }
}

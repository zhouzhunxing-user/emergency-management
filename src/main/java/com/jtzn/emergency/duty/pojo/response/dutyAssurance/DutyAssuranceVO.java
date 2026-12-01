package com.jtzn.emergency.duty.pojo.response.dutyAssurance;

import com.jtzn.emergency.duty.entity.DutyAssuranceAttachment;
import com.jtzn.emergency.duty.entity.DutyAssuranceLog;
import com.jtzn.emergency.duty.entity.DutyAssuranceTask;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * 保障任务详情。
 */
@Data
@AllArgsConstructor
public class DutyAssuranceVO {

    /** 任务 */
    private DutyAssuranceTask task;

    /** 流转日志 */
    private List<DutyAssuranceLog> logs;

    /** 附件 */
    private List<DutyAssuranceAttachment> attachments;
}

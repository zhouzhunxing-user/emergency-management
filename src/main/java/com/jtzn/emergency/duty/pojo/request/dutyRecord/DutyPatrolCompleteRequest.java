package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.Set;

/** 正常巡查提交；检查项按保存的任务快照从零编号。 */
public record DutyPatrolCompleteRequest(@Size(max = 20) Set<@PositiveOrZero Integer> checkedItems,
                                        @Size(max = 1000) String executionNote, String videoQuality,
                                        /** 点位离线或无可用视频流时，是否已通过监控大屏/现场人工核验 */
                                        Boolean manualVerified) {
}

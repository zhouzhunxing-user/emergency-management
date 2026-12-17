package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.duty.entity.DutyGroup;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyGroupLeaderRequest;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyGroupRequest;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyScheduleAdjustRequest;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyScheduleCellRequest;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyScheduleGenerateRequest;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyLeaderCandidateVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyMyScheduleVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleLedgerVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleLogVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleMetaVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutySchedulePreviewVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleSuggestVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyShiftContextVO;

import java.time.LocalDate;
import java.util.List;

/**
 * 值班安排服务。
 */
public interface DutyScheduleService {

    DutyScheduleMetaVO meta();

    List<DutyGroup> listGroups();

    List<DutyLeaderCandidateVO> memberCandidates();

    List<DutyLeaderCandidateVO> leaderCandidates(Long groupId);

    void setLeader(Long groupId, DutyGroupLeaderRequest request);

    void saveGroup(DutyGroupRequest request);

    void deleteGroup(Long groupId);

    DutyScheduleVO getSchedule(String month);

    DutyScheduleVO generate(DutyScheduleGenerateRequest request);

    /**
     * 次月生成建议：优先承接上月月末轮转，无上月数据时按班次/班组数量推荐模板。
     */
    DutyScheduleSuggestVO suggestGenerate(String month);

    /**
     * 生成预览：只读无副作用，按与 generate 完全一致的算法算出整月结果与休整评估。
     */
    DutySchedulePreviewVO preview(DutyScheduleGenerateRequest request);

    DutyScheduleVO updateCell(DutyScheduleCellRequest request);

    DutyScheduleVO adjust(Long scheduleId, DutyScheduleAdjustRequest request);

    List<DutyScheduleLogVO> logs(Long scheduleId);

    DutyScheduleLedgerVO ledger(Integer year, String status, Long groupId, Long userId);

    DutyMyScheduleVO my(String month);

    void publish(Long scheduleId);

    void withdraw(Long scheduleId);

    void delete(Long scheduleId);

    /**
     * 按当前时刻解析已发布排班中的当班与下一班及其班组值班长。
     *
     * @return 班次上下文，未就绪时 ready=false 并带提示
     */
    DutyShiftContextVO shiftContext();

    /**
     * 按交接单的班次快照解析下一班及其班组值班长，用于补正、重新提交时带出接班人。
     *
     * @param dutyDate 交出班次值班日期
     * @param shiftId  交出班次ID
     * @return 班次上下文，未就绪时 ready=false 并带提示
     */
    DutyShiftContextVO shiftContext(LocalDate dutyDate, Long shiftId);
}

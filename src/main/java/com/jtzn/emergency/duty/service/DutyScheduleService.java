package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.duty.entity.DutyGroup;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyGroupLeaderRequest;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyGroupRequest;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyScheduleCellRequest;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyScheduleGenerateRequest;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyLeaderCandidateVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleMetaVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleVO;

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

    DutyScheduleVO updateCell(DutyScheduleCellRequest request);

    void publish(Long scheduleId);

    void withdraw(Long scheduleId);
}

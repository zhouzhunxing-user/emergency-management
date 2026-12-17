package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyCallManualRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyCallQueryRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyCallRegisterRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyCallVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyVoiceStatsVO;

import java.time.LocalDate;

/**
 * 通信受理服务接口
 */
public interface DutyCallService {

    /**
     * 查询当前单位的来电
     *
     * @param param 查询参数
     * @return 来电列表
     */
    PageResult<DutyCallVO> list(DutyCallQueryRequest param, int page, int size);

    /** 统计当前可读机构范围内的语音来电。 */
    PageResult<DutyVoiceStatsVO> voiceStats(LocalDate date, LocalDate endDate, String granularity,
                                           boolean byNumber, String number, int page, int size);

    /**
     * 登记来电并同步生成信息记录
     *
     * @param callId  来电ID
     * @param request 登记参数
     * @return 台账记录
     */
    DutyRecordVO register(Long callId, DutyCallRegisterRequest request);

    /** 手工补录并同步入账。 */
    DutyRecordVO recordManually(DutyCallManualRequest request);

    /** 将待登记来电标记为已忽略（如骚扰/误拨/无效来电）。 */
    void ignore(Long callId, String remark);

    /** 逻辑删除未关联下游业务的来电记录。 */
    void delete(Long callId);
}

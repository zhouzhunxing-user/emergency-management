package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.entity.DutyCall;
import com.jtzn.emergency.duty.entity.DutyComplaint;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyComplaintActionRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyComplaintDirectRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyComplaintVO;

import java.util.List;
import java.util.Map;

public interface DutyComplaintService {
    void createFromCall(DutyCall call, Long actorId);

    /**
     * 工单分页列表，支持服务端 SLA 筛选。
     *
     * @param status    状态（支持 PENDING / PROCESSING 聚合状态）
     * @param keyword   关键词
     * @param mine      仅看我承办
     * @param slaFilter SOON / OVERDUE，可空
     * @param page      页码
     * @param size      每页条数
     * @return 分页结果
     */
    PageResult<DutyComplaint> list(String status, String keyword, boolean mine, String slaFilter, int page, int size);

    default PageResult<DutyComplaint> list(String status, String keyword, boolean mine, int page, int size) {
        return list(status, keyword, mine, null, page, size);
    }

    /**
     * 全量工单统计（与列表同源筛选口径）。
     *
     * @param keyword       关键词
     * @param mine          仅看我承办
     * @param sourceChannel 来源渠道，可空
     * @return all / pending / processing / soon / overdue / closed 计数
     */
    Map<String, Long> summary(String keyword, boolean mine, String sourceChannel);

    default Map<String, Long> summary(String keyword, boolean mine) {
        return summary(keyword, mine, null);
    }

    DutyComplaintVO.Detail detail(Long id);
    List<DutyComplaintVO.Candidate> candidates();
    DutyComplaintVO.ActionResult act(Long id, DutyComplaintActionRequest request);
    DutyComplaintVO.PublicProgress lookup(String code);

    /** 直接登记投诉工单，同事务创建来电、信息记录与投诉单。 */
    DutyComplaintVO.Detail registerDirect(DutyComplaintDirectRequest request);

    /** 模拟接收客服工单（仅 MOCK 模式）。 */
    DutyComplaintVO.Detail simulatePush();
}

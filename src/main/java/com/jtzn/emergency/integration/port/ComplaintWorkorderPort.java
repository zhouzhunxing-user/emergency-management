package com.jtzn.emergency.integration.port;

import com.jtzn.emergency.duty.entity.DutyComplaint;
import com.jtzn.emergency.integration.pojo.PortResult;

/**
 * 客服工单系统（96122）端口：把本系统投诉办结结果回写外部客服。
 */
public interface ComplaintWorkorderPort {

    /**
     * 回写投诉办理结果。
     *
     * @param ticket 投诉工单
     * @return 调用结果
     */
    PortResult pushFeedback(DutyComplaint ticket);
}

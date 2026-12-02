package com.jtzn.emergency.integration.port;

import com.jtzn.emergency.integration.pojo.PortResult;

/**
 * 跨省应急资源共享端口。
 */
public interface CrossProvinceSharePort {

    /**
     * 推送一条共享记录。
     *
     * @param recordId 共享记录ID
     * @return 调用结果
     */
    PortResult push(Long recordId);
}

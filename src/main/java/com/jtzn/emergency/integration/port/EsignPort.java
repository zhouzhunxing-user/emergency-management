package com.jtzn.emergency.integration.port;

import com.jtzn.emergency.integration.pojo.PortResult;

/**
 * 电子签章端口。
 */
public interface EsignPort {

    /**
     * 签署文件。
     *
     * @param docRef 文件引用
     * @param userId 签署人
     * @return 调用结果
     */
    PortResult sign(String docRef, Long userId);
}

package com.jtzn.emergency.integration.port;

import com.jtzn.emergency.integration.pojo.PortResult;

import java.util.List;

/**
 * 短信、邮件、企业微信发送端口，由业务中台提供。
 */
public interface SmsEmailPort {

    /**
     * 发送外部消息。
     *
     * @param channel   渠道 SMS/EMAIL/WECHAT
     * @param receivers 接收人
     * @param title     标题
     * @param content   内容
     * @return 调用结果
     */
    PortResult send(String channel, List<String> receivers, String title, String content);
}

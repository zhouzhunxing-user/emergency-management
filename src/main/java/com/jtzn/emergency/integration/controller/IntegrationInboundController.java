package com.jtzn.emergency.integration.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.integration.IntegrationSignFilter;
import com.jtzn.emergency.integration.pojo.IntegrationPushResultVO;
import com.jtzn.emergency.integration.service.IntegrationInboundService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 外部平台统一推送入口，签名由 IntegrationSignFilter 校验。
 */
@RestController
@RequiredArgsConstructor
public class IntegrationInboundController {

    private final IntegrationInboundService inboundService;

    /**
     * 接收外部推送。
     *
     * @param capability 能力编码
     * @param payload    推送报文
     * @param request    原始请求，携带过滤器写入的应用标识与摘要
     * @return 处理结果
     */
    @PostMapping("/open/integration/{capability}/push")
    public ApiResult<IntegrationPushResultVO> push(@PathVariable String capability,
                                                   @RequestBody JsonNode payload,
                                                   HttpServletRequest request) {
        String app = (String) request.getAttribute(IntegrationSignFilter.ATTR_APP);
        String digest = (String) request.getAttribute(IntegrationSignFilter.ATTR_DIGEST);
        return ApiResult.ok(inboundService.push(capability, app, payload, digest));
    }
}

package com.jtzn.emergency.system.log;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 操作日志辅助工具：统一采集请求来源信息。
 */
public final class OperationLogSupport {

    private static final java.util.Set<String> SAFE_FAILURES = java.util.Set.of(
            "无操作权限", "业务规则拒绝", "接口返回失败", "请求执行异常");

    public static String safeFailure(String value) {
        return value != null && SAFE_FAILURES.contains(value) ? value : "请求失败（不展示原始异常）";
    }

    private OperationLogSupport() {
    }

    /**
     * 填充请求路径、方法与客户端IP。
     *
     * @param entry 日志内容
     */
    public static void fillRequestInfo(OperationLogEntry entry) {
        if (entry == null || !(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return;
        }
        HttpServletRequest request = attributes.getRequest();
        entry.setRequestUri(abbreviate(request.getRequestURI(), 200));
        entry.setRequestMethod(request.getMethod());
        String ip = request.getRemoteAddr();
        entry.setClientIp(abbreviate(ip, 64));
    }

    /**
     * 截断文本。
     *
     * @param value     原文
     * @param maxLength 最大长度
     * @return 截断后的文本
     */
    public static String abbreviate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}

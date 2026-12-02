package com.jtzn.emergency.integration.pojo;

/**
 * 出站端口调用结果。
 *
 * @param result  结果 SIMULATED/SUCCESS/FAILED
 * @param message 结果说明
 */
public record PortResult(String result, String message) {

    /** 模拟 */
    public static final String SIMULATED = "SIMULATED";
    /** 成功 */
    public static final String SUCCESS = "SUCCESS";
    /** 失败 */
    public static final String FAILED = "FAILED";

    /**
     * 模拟结果。
     *
     * @param message 说明
     * @return 结果
     */
    public static PortResult simulated(String message) {
        return new PortResult(SIMULATED, message);
    }

    /**
     * 真实成功。
     *
     * @param message 说明
     * @return 结果
     */
    public static PortResult success(String message) {
        return new PortResult(SUCCESS, message);
    }

    /**
     * 调用失败。
     *
     * @param message 说明
     * @return 结果
     */
    public static PortResult failed(String message) {
        return new PortResult(FAILED, message);
    }

    /**
     * 是否失败。
     *
     * @return 是否失败
     */
    public boolean isFailed() {
        return FAILED.equals(result);
    }
}

package com.jtzn.emergency.integration.inbound;

/**
 * 入站处理上下文。
 *
 * @param orgId   数据归属机构
 * @param batchNo 批次号
 * @param source  数据来源：PUSH=外部实时推送 / IMPORT=手工表格导入
 */
public record InboundContext(Long orgId, String batchNo, String source) {

    /** 来源：外部实时推送 */
    public static final String SOURCE_PUSH = "PUSH";
    /** 来源：手工表格导入 */
    public static final String SOURCE_IMPORT = "IMPORT";

    /**
     * 兼容原有两参构造，默认按外部推送处理。
     *
     * @param orgId   数据归属机构
     * @param batchNo 批次号
     */
    public InboundContext(Long orgId, String batchNo) {
        this(orgId, batchNo, SOURCE_PUSH);
    }

    /**
     * 是否手工导入来源。
     *
     * @return 是否手工导入
     */
    public boolean manualImport() {
        return SOURCE_IMPORT.equalsIgnoreCase(source);
    }
}

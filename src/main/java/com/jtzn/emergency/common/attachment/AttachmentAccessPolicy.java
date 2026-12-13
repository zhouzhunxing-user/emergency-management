package com.jtzn.emergency.common.attachment;

/**
 * 附件访问策略 SPI：把「某种业务对象的附件谁能看、谁能传、谁能删」下放到业务模块实现，
 * 彻底消除 {@code common} 包对业务模块 Mapper 的反向依赖。
 * <p>
 * 新增附件业务类型时：在 {@link AttachmentBizType} 登记枚举，再在对应业务模块实现本接口并标注
 * {@code @Component} 即可，{@code AttachmentService} 无需改动。
 */
public interface AttachmentAccessPolicy {

    /**
     * 本策略负责的业务类型。
     *
     * @return 业务类型
     */
    AttachmentBizType bizType();

    /**
     * 校验可读。
     *
     * @param bizId 业务对象ID
     */
    void assertReadable(Long bizId);

    /**
     * 校验可写（上传）。
     *
     * @param bizId 业务对象ID
     */
    void assertWritable(Long bizId);

    /**
     * 校验可删除：默认只允许上传人本人删除，业务模块可按自身规则覆盖。
     *
     * @param bizId           业务对象ID
     * @param attachmentOrgId 附件归属机构
     * @param uploadUserId    上传人ID
     */
    default void assertDeletable(Long bizId, Long attachmentOrgId, Long uploadUserId) {
        throw new org.springframework.security.access.AccessDeniedException("只能删除本人上传的附件");
    }

    /**
     * 列表结果是否已由业务校验放行跨机构（如已发布并对外共享的知识文献）。
     *
     * @return 是否允许跨机构列表
     */
    default boolean allowCrossOrgList() {
        return false;
    }
}

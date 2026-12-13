package com.jtzn.emergency.resource.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 应急资源共享协作目标单位：替代裸手输接收方，预置邻省交通厅与外部联动单位。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_share_target")
public class ResourceShareTarget extends BaseEntity {

    /** 主键ID */
    @TableId(type = IdType.AUTO)
    private Long targetId;

    /** 归属机构：0 为全平台预置，非 0 为机构自建补充单位 */
    private Long orgId;

    /** 单位名称 */
    private String targetName;

    /** 类型 NEIGHBOR_PROVINCE 邻省交通厅 / EXTERNAL_PARTNER 外部联动单位 */
    private String targetType;

    /** 默认共享渠道 */
    private String channelDefault;

    /** 联系方式 */
    private String contactInfo;

    /** 排序 */
    private Integer sortOrder;

    /** 状态 1启用 0停用 */
    private Integer status;
}

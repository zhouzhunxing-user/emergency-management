package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 通知规则，对应表 emg_duty_notice_rule。orgId 为 0 表示系统默认，机构可覆盖。
 */
@TableName("emg_duty_notice_rule")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class DutyNoticeRule extends BaseEntity {

    /** 规则ID */
    @TableId(type = IdType.AUTO)
    private Long ruleId;

    /** 机构ID，0 表示系统默认 */
    private Long orgId;

    /** 场景编码 */
    private String sceneCode;

    /** 场景名称 */
    private String sceneName;

    /** 所属模块 */
    private String module;

    /** INFO/WARN/DANGER */
    private String level;

    /** 是否启用：1是，0否 */
    private Integer enabled;

    /** 接收角色编码，逗号分隔 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String receiverRoles;

    /** 指定接收人ID，逗号分隔 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String receiverUserIds;

    /** 通知方式，逗号分隔：SITE/SMS/EMAIL/WECHAT */
    private String channels;

    /** 超时升级分钟数，0 表示不升级 */
    private Integer escalateMinutes;

    /** 升级接收角色编码，逗号分隔 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String escalateRoles;

    /** 排序 */
    private Integer sortOrder;

    /** 场景说明 */
    private String description;
}

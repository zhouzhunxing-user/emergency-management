package com.jtzn.emergency.duty.pojo.request.dutyNotice;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.List;

/**
 * 通知规则保存参数。
 */
@Data
public class DutyNoticeRuleSaveRequest {

    /** 场景编码，不允许修改 */
    @NotBlank(message = "场景编码不能为空")
    private String sceneCode;

    /** INFO/WARN/DANGER，不传保持原值 */
    private String level;

    /** 是否启用，不传保持原值 */
    private Boolean enabled;

    /** 接收角色编码 */
    private List<String> receiverRoles;

    /** 指定接收人ID */
    private List<Long> receiverUserIds;

    /** 通知方式，当前仅站内信生效 */
    private List<String> channels;

    /** 超时升级分钟数，0 表示不升级 */
    private Integer escalateMinutes;

    /** 升级接收角色编码 */
    private List<String> escalateRoles;
}

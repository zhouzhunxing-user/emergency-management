package com.jtzn.emergency.duty.pojo.response.dutyNotice;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 通知规则响应：机构已覆盖时返回机构配置，否则返回系统默认。
 */
@Data
public class DutyNoticeRuleVO {

    private Long ruleId;

    private String sceneCode;

    private String sceneName;

    private String module;

    /** INFO/WARN/DANGER */
    private String level;

    private Boolean enabled;

    private List<String> receiverRoles = new ArrayList<>();

    private List<Long> receiverUserIds = new ArrayList<>();

    private List<String> channels = new ArrayList<>();

    private Integer escalateMinutes;

    private List<String> escalateRoles = new ArrayList<>();

    private String description;

    /** 当前机构是否已自定义覆盖默认规则 */
    private Boolean customized;
}

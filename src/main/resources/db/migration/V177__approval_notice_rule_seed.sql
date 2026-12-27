-- 补齐统一审批节点待办提醒场景默认规则，确保多级审批与指定审批人/角色节点可正常推送站内信。
-- receiver_roles 置 NULL，仅投递审批引擎解析出的当前节点精确审批人（机构覆盖配置可按需追加）。

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'APPROVAL_STEP', '统一审批节点待办提醒', '审批管理', 'INFO', 1,
       NULL, NULL, 'SITE', 0, NULL, 12,
       '统一审批流转到待审批节点时，自动向当前节点审批人发送站内待办提醒', 0
WHERE NOT EXISTS (
    SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'APPROVAL_STEP' AND `org_id` = 0
);

-- 应急资源资质到期提醒场景。

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'RESOURCE_CERT_EXPIRING', '应急人员资质到期提醒', '应急资源', 'WARN', 1,
       'BUSINESS_ADMIN,DUTY_LEADER', NULL, 'SITE', 0, NULL, 8,
       '人员资质有效期不足 60 天时提醒机构资源管理员', 0
WHERE NOT EXISTS (
    SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'RESOURCE_CERT_EXPIRING' AND `org_id` = 0
);

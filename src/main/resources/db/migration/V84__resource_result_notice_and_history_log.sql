-- 资源审批结果通知、申请人记录与历史调拨日志补录。

ALTER TABLE `emg_resource_stock_move`
    ADD COLUMN `applicant_id` bigint DEFAULT NULL COMMENT '申请人ID' AFTER `operator`;

ALTER TABLE `emg_resource_transfer`
    ADD COLUMN `applicant_id` bigint DEFAULT NULL COMMENT '申请人ID' AFTER `applicant`;

-- 历史调拨单补录进度，避免旧单据进度为空。
INSERT INTO `emg_resource_transfer_log` (`org_id`, `transfer_id`, `action`, `operator`, `remark`)
SELECT COALESCE(t.from_org_id, t.org_id), t.transfer_id, 'CREATE', t.applicant, '历史单据补录：提交调拨申请'
FROM `emg_resource_transfer` t
WHERE NOT EXISTS (
    SELECT 1 FROM `emg_resource_transfer_log` l
    WHERE l.transfer_id = t.transfer_id AND l.action = 'CREATE'
);

INSERT INTO `emg_resource_transfer_log` (`org_id`, `transfer_id`, `action`, `operator`, `remark`)
SELECT COALESCE(t.from_org_id, t.org_id), t.transfer_id, 'NOTE', COALESCE(t.approver, t.applicant),
       CONCAT('历史状态：', t.status)
FROM `emg_resource_transfer` t
WHERE t.status <> 'PENDING'
  AND NOT EXISTS (
    SELECT 1 FROM `emg_resource_transfer_log` l
    WHERE l.transfer_id = t.transfer_id AND l.action = 'NOTE'
  );

INSERT INTO `emg_template`
(`org_id`, `template_type`, `template_code`, `template_name`, `title_template`, `content_template`, `headers`, `description`, `enabled`)
VALUES
(0, 'NOTICE', 'RESOURCE_STOCK_RESULT', '出入库审批结果',
 '{orgName} 出入库单 {moveNo} 审批结果', '{materialName} {quantity}{unit} 已{result}。', NULL,
 '出入库审批完成后通知申请人', 1),
(0, 'NOTICE', 'RESOURCE_TRANSFER_RESULT', '调拨审批结果',
 '{orgName} 调拨单 {transferNo} 审批结果', '{materialName} {quantity}{unit} 调拨申请已{result}。', NULL,
 '调拨审批完成后通知申请人', 1);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'RESOURCE_STOCK_RESULT', '出入库审批结果', '应急资源', 'INFO', 1, NULL, NULL,
       'SITE', 0, NULL, 13, '审批完成后通知单据申请人', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'RESOURCE_STOCK_RESULT' AND `org_id` = 0);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'RESOURCE_TRANSFER_RESULT', '调拨审批结果', '应急资源', 'INFO', 1, NULL, NULL,
       'SITE', 0, NULL, 14, '审批完成后通知调拨申请人', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'RESOURCE_TRANSFER_RESULT' AND `org_id` = 0);

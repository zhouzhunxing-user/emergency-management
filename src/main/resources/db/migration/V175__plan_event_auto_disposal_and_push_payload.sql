-- ============================================================================
-- 应急预案模块：外部事件自动生成处置方案初稿与完整推送报文
-- 1. emg_plan_push 增量补齐 payload_json（推送完整 JSON 报文）
-- 2. 幂等预置 2 个站内通知场景：外部事件自动生成初稿 / 外部事件待人工处理
-- ============================================================================

-- 1. 推送记录表新增完整推送报文字段（幂等）
SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_plan_push` ADD COLUMN `payload_json` mediumtext DEFAULT NULL COMMENT ''推送完整JSON报文'' AFTER `receipt`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_plan_push' AND COLUMN_NAME = 'payload_json');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2. 通知模板：外部事件已自动生成处置方案初稿
INSERT INTO `emg_template`
(`org_id`, `template_type`, `template_code`, `template_name`, `title_template`, `content_template`, `headers`, `description`, `enabled`)
SELECT 0, 'NOTICE', 'PLAN_EVENT_DISPOSAL_READY', '外部事件已自动生成处置方案初稿',
       '{orgName} 收到外部事件「{title}」，已自动生成处置方案初稿',
       '事件编号 {eventNo}（{category} / {level}），系统已依据{sourceName}自动生成处置方案 {disposalNo}，请尽快核对确认并推送。',
       NULL, '外部事件推送后系统自动生成处置方案初稿，提醒值班人员核对确认并推送', 1
WHERE NOT EXISTS (
    SELECT 1 FROM `emg_template`
    WHERE `org_id` = 0 AND `template_type` = 'NOTICE' AND `template_code` = 'PLAN_EVENT_DISPOSAL_READY' AND `deleted` = 0
);

-- 通知规则：外部事件已自动生成处置方案初稿
INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'PLAN_EVENT_DISPOSAL_READY', '外部事件已自动生成处置方案初稿', '应急预案', 'WARN', 1, NULL, NULL,
       'SITE', 0, NULL, 18, '外部事件推送后系统自动生成处置方案初稿，提醒值班人员核对确认并推送', 0
WHERE NOT EXISTS (
    SELECT 1 FROM `emg_duty_notice_rule`
    WHERE `scene_code` = 'PLAN_EVENT_DISPOSAL_READY' AND `org_id` = 0
);

-- 通知模板：外部事件待定级或人工生成方案
INSERT INTO `emg_template`
(`org_id`, `template_type`, `template_code`, `template_name`, `title_template`, `content_template`, `headers`, `description`, `enabled`)
SELECT 0, 'NOTICE', 'PLAN_EVENT_PENDING_HANDLE', '外部事件待定级或人工生成方案',
       '{orgName} 收到外部事件「{title}」，待人工处理',
       '事件编号 {eventNo}（{category} / {level}）暂未自动匹配到本机构已发布预案或模板，请尽快定级并生成处置方案。',
       NULL, '外部事件推送后暂未匹配到本机构已发布预案或模板，提醒值班人员人工定级并生成处置方案', 1
WHERE NOT EXISTS (
    SELECT 1 FROM `emg_template`
    WHERE `org_id` = 0 AND `template_type` = 'NOTICE' AND `template_code` = 'PLAN_EVENT_PENDING_HANDLE' AND `deleted` = 0
);

-- 通知规则：外部事件待定级或人工生成方案
INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'PLAN_EVENT_PENDING_HANDLE', '外部事件待定级或人工生成方案', '应急预案', 'WARN', 1, NULL, NULL,
       'SITE', 0, NULL, 19, '外部事件推送后暂未匹配到本机构已发布预案或模板，提醒值班人员人工定级并生成处置方案', 0
WHERE NOT EXISTS (
    SELECT 1 FROM `emg_duty_notice_rule`
    WHERE `scene_code` = 'PLAN_EVENT_PENDING_HANDLE' AND `org_id` = 0
);

-- ============================================================================
-- 模块 7 · 批 7A：融合语音调度台与客服投诉全链路闭环
-- 1. 扩展 emg_duty_call：通话类型、实时语音状态、录音与 AI 转写、参会人
-- 2. 新建 emg_duty_voice_action：语音调度控制与审计流水
-- 3. 扩展 emg_duty_complaint：来源渠道、外部回写状态、回访满意度
-- 4. 新增两个动态权限按钮：语音坐席呼叫 / 语音指挥调度
-- 全部语句幂等可重跑（IF NOT EXISTS / INSERT IGNORE）
-- ============================================================================

-- ---------------------------------------------------------------------------
-- 1. 通话表：支持呼入/外呼/会议/群呼与实时状态
-- ---------------------------------------------------------------------------
ALTER TABLE `emg_duty_call`
    MODIFY COLUMN `intake_mode` varchar(20) NOT NULL DEFAULT 'LEGACY' COMMENT '入账方式 MANUAL/LEGACY/DEMO/EXTERNAL/SIMULATED';

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_call` ADD COLUMN `call_direction` varchar(20) NOT NULL DEFAULT ''INBOUND'' COMMENT ''通话类型 INBOUND/OUTBOUND/CONFERENCE/GROUP_CALL'' AFTER `channel`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_call' AND COLUMN_NAME = 'call_direction');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_call` ADD COLUMN `voice_state` varchar(20) NOT NULL DEFAULT ''ENDED'' COMMENT ''语音状态 RINGING/ACTIVE/ENDED'' AFTER `call_status`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_call' AND COLUMN_NAME = 'voice_state');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_call` ADD COLUMN `recording_ref` varchar(255) DEFAULT NULL COMMENT ''录音文件标识或地址'' AFTER `duration_seconds`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_call' AND COLUMN_NAME = 'recording_ref');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_call` ADD COLUMN `transcript_text` text COMMENT ''语音转写文本'' AFTER `recording_ref`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_call' AND COLUMN_NAME = 'transcript_text');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_call` ADD COLUMN `ai_summary` varchar(500) DEFAULT NULL COMMENT ''语音智能摘要'' AFTER `transcript_text`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_call' AND COLUMN_NAME = 'ai_summary');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_call` ADD COLUMN `participants_json` text COMMENT ''参会人/群呼对象清单 JSON'' AFTER `ai_summary`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_call' AND COLUMN_NAME = 'participants_json');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_call` ADD COLUMN `answered_at` datetime DEFAULT NULL COMMENT ''接听时间'' AFTER `participants_json`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_call' AND COLUMN_NAME = 'answered_at');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_call` ADD COLUMN `ended_at` datetime DEFAULT NULL COMMENT ''挂断时间'' AFTER `answered_at`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_call' AND COLUMN_NAME = 'ended_at');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_call` ADD KEY `idx_duty_call_org_voice_state` (`org_id`, `channel`, `voice_state`, `call_time`)',
    'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_call' AND INDEX_NAME = 'idx_duty_call_org_voice_state');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 2. 语音调度指令审计表
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `emg_duty_voice_action` (
    `action_id` bigint NOT NULL AUTO_INCREMENT COMMENT '指令ID',
    `org_id` bigint NOT NULL COMMENT '所属机构ID',
    `call_id` bigint NOT NULL COMMENT '关联通话ID',
    `action_type` varchar(32) NOT NULL COMMENT 'DIAL/ANSWER/HANGUP/MONITOR/BARGE_IN/FORCE_DISCONNECT/CONFERENCE/GROUP_CALL/ASR_TRANSCRIBE',
    `operator_id` bigint NOT NULL COMMENT '操作人ID',
    `operator_name` varchar(50) NOT NULL COMMENT '操作人姓名',
    `target_info` varchar(500) DEFAULT NULL COMMENT '目标号码/参会人摘要',
    `dispatch_mode` varchar(20) NOT NULL DEFAULT 'SIMULATED' COMMENT 'SIMULATED/LIVE',
    `result_status` varchar(20) NOT NULL DEFAULT 'SUCCESS' COMMENT 'SUCCESS/FAILED',
    `remark` varchar(500) DEFAULT NULL COMMENT '调度说明或原因',
    `create_by` bigint DEFAULT NULL,
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_by` bigint DEFAULT NULL,
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted` int NOT NULL DEFAULT 0,
    PRIMARY KEY (`action_id`),
    KEY `idx_voice_action_call` (`org_id`, `call_id`, `action_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='语音调度控制与审计流水';

-- ---------------------------------------------------------------------------
-- 3. 投诉工单：来源渠道、外部回写状态、回访满意度
-- ---------------------------------------------------------------------------
SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_complaint` ADD COLUMN `source_channel` varchar(24) NOT NULL DEFAULT ''MANUAL'' COMMENT ''来源 CUSTOMER_PUSH/VOICE_CALL/MANUAL/IMPORT'' AFTER `source_order_no`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_complaint' AND COLUMN_NAME = 'source_channel');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_complaint` ADD COLUMN `callback_status` varchar(20) NOT NULL DEFAULT ''NONE'' COMMENT ''回写外部客服状态 NONE/SIMULATED/SYNCED/FAILED'' AFTER `public_feedback`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_complaint' AND COLUMN_NAME = 'callback_status');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_complaint` ADD COLUMN `callback_time` datetime DEFAULT NULL COMMENT ''最近回写时间'' AFTER `callback_status`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_complaint' AND COLUMN_NAME = 'callback_time');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_complaint` ADD COLUMN `callback_remark` varchar(500) DEFAULT NULL COMMENT ''回写说明或失败原因'' AFTER `callback_time`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_complaint' AND COLUMN_NAME = 'callback_remark');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_complaint` ADD COLUMN `satisfaction_score` tinyint DEFAULT NULL COMMENT ''回访满意度 1~5'' AFTER `callback_remark`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_complaint' AND COLUMN_NAME = 'satisfaction_score');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_complaint` ADD COLUMN `satisfaction_note` varchar(500) DEFAULT NULL COMMENT ''回访意见'' AFTER `satisfaction_score`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_complaint' AND COLUMN_NAME = 'satisfaction_note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_complaint` ADD COLUMN `revisit_time` datetime DEFAULT NULL COMMENT ''回访时间'' AFTER `satisfaction_note`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_complaint' AND COLUMN_NAME = 'revisit_time');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_duty_complaint` ADD COLUMN `revisit_by_name` varchar(50) DEFAULT NULL COMMENT ''回访人'' AFTER `revisit_time`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_duty_complaint' AND COLUMN_NAME = 'revisit_by_name');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 按关联来电渠道回填存量投诉来源
UPDATE `emg_duty_complaint` cp
    JOIN `emg_duty_call` c ON c.call_id = cp.call_id
SET cp.source_channel = CASE
        WHEN c.channel = 'CUSTOMER' AND cp.source_order_no IS NOT NULL AND TRIM(cp.source_order_no) <> '' THEN 'CUSTOMER_PUSH'
        WHEN c.channel = 'VOICE' THEN 'VOICE_CALL'
        ELSE 'MANUAL'
    END
WHERE cp.source_channel = 'MANUAL';

-- ---------------------------------------------------------------------------
-- 4. 动态 RBAC 权限按钮（parent_id = 22，安全未占用 ID 2223/2224）
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO sys_menu (menu_id, parent_id, sort_order, menu_name, menu_type, route, component, perms, icon, visible, status, is_cache)
VALUES (2223, 22, 14, '语音坐席呼叫', 'F', NULL, NULL, 'emg:duty:comm:call', NULL, 0, 1, 0),
       (2224, 22, 15, '语音指挥调度', 'F', NULL, NULL, 'emg:duty:comm:monitor', NULL, 0, 1, 0);

-- 语音坐席呼叫：全部值守角色可用
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, 2223 FROM sys_role r
WHERE r.deleted = 0 AND r.status = 1
  AND r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER', 'DUTY_OPERATOR');

-- 语音指挥调度：仅管理员与值班长，体现真实调度层级
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, 2224 FROM sys_role r
WHERE r.deleted = 0 AND r.status = 1
  AND r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER');

-- ============================================================================
-- 批 9 · 终极收官全量交付（FINAL-01/03/07 共用通知场景）
-- 1. 补齐 8 个新增通知场景的站内信文案模板（emg_template，幂等 INSERT IGNORE）
-- 2. 补齐对应默认规则（emg_duty_notice_rule，默认启用 SITE 站内信）
-- 3. 评估报告分类目录：emg_report.report_type 索引（外部上传按分类归档）
-- 全部语句幂等可重跑；不修改 V1~V150 任何历史脚本。
-- ============================================================================

-- ---------------------------------------------------------------------------
-- 1. 新增通知场景：站内信文案模板
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO `emg_template`
(`org_id`, `template_type`, `template_code`, `template_name`, `title_template`, `content_template`, `headers`, `description`, `enabled`)
VALUES
(0, 'NOTICE', 'ASSURANCE_DUE_SOON', '保障任务临期超期预警',
 '{orgName} 保障任务「{taskTitle}」{dueState}',
 '保障任务「{taskTitle}」（{taskNo}）时限 {dueAt}，当前{dueState}，请尽快办理或申请延期。',
 NULL, '定时扫描未办结保障任务，临期 24 小时内或已逾期时提醒承办人', 1),
(0, 'NOTICE', 'TRANSFER_DUE_SOON', '转接咨诉临期超期预警',
 '{orgName} 转接咨诉「{taskTitle}」{dueState}',
 '转接咨诉「{taskTitle}」（{taskNo}）时限 {dueAt}，当前{dueState}，请尽快闭环。',
 NULL, '定时扫描未闭环转接咨诉，临期 24 小时内或已逾期时提醒承办人', 1),
(0, 'NOTICE', 'TRANSPORT_CERT_EXPIRING', '运力证照到期预警',
 '{orgName} {certCount} 项运力证照即将到期或已过期',
 '{itemSummary}。请及时办理保险续保、车辆年检或驾驶证换证，避免运力被调度排除。',
 NULL, '每日扫描车辆保险、年检与驾驶员驾照到期情况，提醒运力管理员', 1),
(0, 'NOTICE', 'CONTACT_BIRTHDAY', '通讯录生日提醒',
 '个人通讯录生日提醒：{contactName}',
 '{contactName}（{orgName}{contactTitle}）{birthdayText}，记得送上祝福。',
 NULL, '每日扫描个人通讯录，联系人生日当天或未来 3 天内提醒', 1),
(0, 'NOTICE', 'KNOWLEDGE_AUDIT_FLOW', '知识文献审核流转',
 '{orgName} 知识文献「{docTitle}」{action}',
 '知识文献「{docTitle}」（{docNo}）{action}，请及时处理。',
 NULL, '知识文献提交审核通知审核人、审核结果通知作者', 1),
(0, 'NOTICE', 'TRANSFER_WORKFLOW', '转接咨诉流转提醒',
 '{orgName} 转接咨诉「{taskTitle}」{action}',
 '转接咨诉「{taskTitle}」（{taskNo}）{action}，时限 {dueAt}，请及时办理。',
 NULL, '转接咨诉提交审批通知审批人、分派/退回通知承办人或发起人', 1),
(0, 'NOTICE', 'COMPLAINT_DISPATCH', '投诉工单交办提醒',
 '{orgName} 投诉工单「{complaintTitle}」{action}',
 '投诉工单「{complaintTitle}」（{complaintNo}）{action}，请及时处理并回访。',
 NULL, '投诉工单分派/改派通知承办人、办结通知受理人', 1),
(0, 'NOTICE', 'REPORT_CONFIRM_FLOW', '评估报告确认流转',
 '{orgName} 评估报告「{reportTitle}」{action}',
 '评估报告「{reportTitle}」（{reportNo}）{action}，请及时处理。',
 NULL, '评估报告确认/撤回通知报告编辑与确认人', 1);

-- ---------------------------------------------------------------------------
-- 2. 新增通知场景：默认规则（默认启用 SITE 站内信）
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
VALUES
(0, 'ASSURANCE_DUE_SOON', '保障任务临期超期预警', '应急值守', 'WARN', 1, NULL, NULL, 'SITE', 0, NULL, 71,
 '定时扫描未办结保障任务，临期 24 小时内或已逾期时提醒承办人', 0),
(0, 'TRANSFER_DUE_SOON', '转接咨诉临期超期预警', '应急值守', 'WARN', 1, NULL, NULL, 'SITE', 0, NULL, 72,
 '定时扫描未闭环转接咨诉，临期 24 小时内或已逾期时提醒承办人', 0),
(0, 'TRANSPORT_CERT_EXPIRING', '运力证照到期预警', '应急资源', 'WARN', 1, NULL, NULL, 'SITE', 0, NULL, 73,
 '每日扫描车辆保险、年检与驾驶员驾照到期情况，提醒运力管理员', 0),
(0, 'CONTACT_BIRTHDAY', '通讯录生日提醒', '应急值守', 'INFO', 1, NULL, NULL, 'SITE', 0, NULL, 74,
 '每日扫描个人通讯录，联系人生日当天或未来 3 天内提醒', 0),
(0, 'KNOWLEDGE_AUDIT_FLOW', '知识文献审核流转', '应急资源', 'WARN', 1, NULL, NULL, 'SITE', 0, NULL, 75,
 '知识文献提交审核通知审核人、审核结果通知作者', 0),
(0, 'TRANSFER_WORKFLOW', '转接咨诉流转提醒', '应急值守', 'WARN', 1, NULL, NULL, 'SITE', 0, NULL, 76,
 '转接咨诉提交审批通知审批人、分派/退回通知承办人或发起人', 0),
(0, 'COMPLAINT_DISPATCH', '投诉工单交办提醒', '应急值守', 'WARN', 1, NULL, NULL, 'SITE', 0, NULL, 77,
 '投诉工单分派/改派通知承办人、办结通知受理人', 0),
(0, 'REPORT_CONFIRM_FLOW', '评估报告确认流转', '应急评估', 'WARN', 1, NULL, NULL, 'SITE', 0, NULL, 78,
 '评估报告确认/撤回通知报告编辑与确认人', 0);

-- ---------------------------------------------------------------------------
-- 3. 评估报告分类：外部上传按报告类型归档，支撑按分类筛选与全文检索
-- ---------------------------------------------------------------------------
SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_report` ADD COLUMN `report_type` varchar(32) NOT NULL DEFAULT ''EXTERNAL'' COMMENT ''报告类型 EVAL_SYSTEM/EVAL_CAPABILITY/EVAL_RESOURCE/EVAL_PLAN/EVAL_EFFECT/EVAL_LOSS/EXTERNAL'' AFTER `report_no`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_report' AND COLUMN_NAME = 'report_type');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_report` ADD INDEX `idx_report_type` (`org_id`, `report_type`, `create_time`)',
    'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_report' AND INDEX_NAME = 'idx_report_type');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

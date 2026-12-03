-- WP-22 评估支撑数据：灾害损失核定参考标准、评估通知场景与文案模板。

INSERT INTO `emg_eval_loss_standard` (`category`, `item_name`, `unit`, `unit_amount`, `basis_desc`, `status`)
VALUES
('CASUALTY', '重伤', '人', 8.00, '参考值，按国家赔偿标准据实核定', 1),
('CASUALTY', '轻伤', '人', 3.50, '参考值，按国家赔偿标准据实核定', 1),
('CASUALTY', '死亡', '人', NULL, '按国家赔偿标准据实核定', 1),
('ROAD_PROPERTY', '护栏', '米', NULL, '按路产赔偿标准', 1),
('ROAD_PROPERTY', '路面', '平方米', NULL, '按实际修复工程量', 1),
('VEHICLE', '车辆施救与维修', '辆', NULL, '按保险定损', 1),
('TOLL', '封闭分流', '次', NULL, '按收费系统统计', 1),
('ENVIRONMENT', '污染物清理', '次', NULL, '按第三方处置合同', 1),
('SOCIAL', '舆情与公共服务', '次', NULL, '按舆情监测与投诉统计', 1);

INSERT INTO `emg_template`
(`org_id`, `template_type`, `template_code`, `template_name`, `title_template`, `content_template`, `headers`, `description`, `enabled`)
VALUES
(0, 'NOTICE', 'EVAL_TASK_CREATED', '评估任务创建', '{orgName} 有新的评估任务',
 '评估任务“{taskTitle}”已创建，截止时间 {deadline}，请及时开展评估。', NULL, '事件闭环后自动创建评估任务时发送', 1),
(0, 'NOTICE', 'EVAL_TASK_DUE', '评估任务即将到期', '{orgName} 评估任务即将到期',
 '评估任务“{taskTitle}”将于 {deadline} 到期，请及时完成评估。', NULL, '距离截止时间 7 天且仍是草稿时发送', 1),
(0, 'NOTICE', 'EVAL_TASK_OVERDUE', '评估任务逾期', '{orgName} 评估任务已逾期',
 '评估任务“{taskTitle}”已超过截止时间 {deadline}，请尽快完成。', NULL, '超过截止时间后每 7 天发送一次', 1),
(0, 'NOTICE', 'EVAL_PLAN_LOW_SCORE', '预案评估低分提醒', '{orgName} 预案评估低于提醒线',
 '预案《{planName}》评估得分 {score}，低于提醒线 {line}，请安排修订。', NULL, '预案评估确认且得分低于配置线时发送', 1);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'EVAL_TASK_CREATED', '评估任务创建', '应急评估', 'WARN', 1,
       'BUSINESS_ADMIN', NULL, 'SITE', 0, NULL, 41, '事件闭环后自动创建评估任务时提醒机构管理员', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'EVAL_TASK_CREATED' AND `org_id` = 0);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'EVAL_TASK_DUE', '评估任务即将到期', '应急评估', 'WARN', 1,
       'BUSINESS_ADMIN', NULL, 'SITE', 0, NULL, 42, '距离截止时间 7 天时提醒机构管理员', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'EVAL_TASK_DUE' AND `org_id` = 0);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'EVAL_TASK_OVERDUE', '评估任务逾期', '应急评估', 'WARN', 1,
       'BUSINESS_ADMIN', NULL, 'SITE', 0, NULL, 43, '超过截止时间后每 7 天提醒机构管理员', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'EVAL_TASK_OVERDUE' AND `org_id` = 0);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'EVAL_PLAN_LOW_SCORE', '预案评估低分提醒', '应急评估', 'WARN', 1,
       'BUSINESS_ADMIN', NULL, 'SITE', 0, NULL, 44, '预案评估得分低于提醒线时提醒预案维护人', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'EVAL_PLAN_LOW_SCORE' AND `org_id` = 0);

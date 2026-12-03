-- WP-26 评估改进建议转办通知。

INSERT INTO `emg_template`
(`org_id`, `template_type`, `template_code`, `template_name`, `title_template`, `content_template`, `headers`, `description`, `enabled`)
VALUES
(0, 'NOTICE', 'EVAL_IMPROVEMENT_CREATED', '评估整改任务已派发', '{orgName} 有新的评估整改任务',
 '评估改进建议已转办为保障任务“{taskTitle}”，请于 {dueAt} 前完成。', NULL, '评估改进建议转办为保障任务时通知责任人', 1);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'EVAL_IMPROVEMENT_CREATED', '评估整改任务已派发', '应急评估', 'WARN', 1,
       'BUSINESS_ADMIN', NULL, 'SITE', 0, NULL, 43, '评估改进建议转办后通知被指定的责任人', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'EVAL_IMPROVEMENT_CREATED' AND `org_id` = 0);

-- 修正通知渠道编码：站内通知统一使用 SITE。
-- V73/V74 中收发文审批超时、考勤异常提醒误写为 IN_APP，导致规则命中后不投递。

UPDATE `emg_duty_notice_rule`
SET `channels` = 'SITE', `update_time` = CURRENT_TIMESTAMP
WHERE `scene_code` IN ('ATTENDANCE_EXCEPTION', 'DOCUMENT_APPROVAL_OVERDUE')
  AND `org_id` = 0
  AND `channels` = 'IN_APP';

-- 统一演示数据的责任人姓名快照，避免与系统用户昵称不一致。
UPDATE `emg_duty_call` c
INNER JOIN `sys_user` u ON u.`user_id` = c.`receiver_id`
SET c.`receiver_name` = u.`nick_name`
WHERE c.`deleted` = 0;

UPDATE `emg_duty_patrol_task` t
INNER JOIN `sys_user` u ON u.`user_id` = t.`owner_id`
SET t.`owner_name` = u.`nick_name`
WHERE t.`deleted` = 0;

UPDATE `emg_duty_record` r
INNER JOIN `sys_user` u ON u.`user_id` = r.`owner_id`
SET r.`owner_name` = u.`nick_name`
WHERE r.`deleted` = 0 AND r.`owner_name` = '王敏';

UPDATE `emg_duty_record` r
INNER JOIN `sys_user` u ON u.`user_id` = r.`assignee_id`
SET r.`assignee_name` = u.`nick_name`
WHERE r.`deleted` = 0 AND r.`assignee_name` IN ('王敏', '张磊');

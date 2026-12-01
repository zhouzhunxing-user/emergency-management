-- 演示数据中的受理人、巡查责任人改为当前有效的省厅值班员账号。
UPDATE `emg_duty_call` c
INNER JOIN `sys_user` u ON u.`user_id` = 103
SET c.`receiver_id` = 103,
    c.`receiver_name` = u.`nick_name`
WHERE c.`deleted` = 0 AND c.`receiver_id` IN (3, 4);

UPDATE `emg_duty_patrol_task` t
INNER JOIN `sys_user` u ON u.`user_id` = 103
SET t.`owner_id` = 103,
    t.`owner_name` = u.`nick_name`
WHERE t.`deleted` = 0 AND t.`owner_id` IN (3, 4);

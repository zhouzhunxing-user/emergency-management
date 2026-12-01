-- 每个班组使用不同组长，避免同一人长期担任全部班组组长。
INSERT INTO `sys_user`
(`user_id`, `username`, `external_employee_no`, `password`, `nick_name`, `org_id`, `dept_id`, `phone`, `status`, `deleted`)
SELECT
    15000 + o.`org_id` * 1000 + n.`n`,
    CONCAT(o.`prefix`, '_leader', LPAD(n.`n`, 2, '0')),
    CONCAT('EMP-', o.`prefix`, '-LEADER-', LPAD(n.`n`, 2, '0')),
    '$2b$10$lcRfcRhzG8uVi9e4AJ/LE.FkkRXve6u/j6CW9Fne7ECegMjfqMoS2',
    CONCAT(o.`short_name`, '值班长', LPAD(n.`n`, 2, '0')),
    o.`org_id`,
    o.`org_id`,
    CONCAT('1390001', LPAD(o.`org_id` * 100 + n.`n`, 4, '0')),
    1,
    0
FROM (
    SELECT 1 AS org_id, 'prov' AS prefix, '省厅' AS short_name
    UNION ALL SELECT 2, 'jt', '交投'
    UNION ALL SELECT 3, 'gs', '高速'
    UNION ALL SELECT 4, 'js', '京石'
    UNION ALL SELECT 5, 'sa', '石安'
) o
JOIN (
    SELECT 2 AS n UNION ALL SELECT 3
) n;

INSERT INTO `sys_user_role` (`user_id`, `role_id`)
SELECT u.`user_id`, 2000 + u.`org_id` * 3
FROM `sys_user` u
WHERE u.`user_id` BETWEEN 16002 AND 20003
  AND u.`deleted` = 0;

INSERT INTO `sys_user_role` (`user_id`, `role_id`)
SELECT u.`user_id`, 2001 + u.`org_id` * 3
FROM `sys_user` u
WHERE u.`user_id` BETWEEN 16002 AND 20003
  AND u.`deleted` = 0;

UPDATE `emg_duty_group` SET `leader_id` = 16002 WHERE `group_id` = 2;
UPDATE `emg_duty_group` SET `leader_id` = 16003 WHERE `group_id` = 3;
UPDATE `emg_duty_group` SET `leader_id` = 17002 WHERE `group_id` = 5;
UPDATE `emg_duty_group` SET `leader_id` = 17003 WHERE `group_id` = 6;
UPDATE `emg_duty_group` SET `leader_id` = 18002 WHERE `group_id` = 8;
UPDATE `emg_duty_group` SET `leader_id` = 18003 WHERE `group_id` = 9;
UPDATE `emg_duty_group` SET `leader_id` = 19002 WHERE `group_id` = 11;
UPDATE `emg_duty_group` SET `leader_id` = 19003 WHERE `group_id` = 12;
UPDATE `emg_duty_group` SET `leader_id` = 20002 WHERE `group_id` = 14;
UPDATE `emg_duty_group` SET `leader_id` = 20003 WHERE `group_id` = 15;

UPDATE `sys_user` SET `nick_name` = '省厅值班长01' WHERE `user_id` = 102;
UPDATE `sys_user` SET `nick_name` = '交投值班长01' WHERE `user_id` = 105;
UPDATE `sys_user` SET `nick_name` = '高速值班长01' WHERE `user_id` = 108;
UPDATE `sys_user` SET `nick_name` = '京石值班长01' WHERE `user_id` = 111;
UPDATE `sys_user` SET `nick_name` = '石安值班长01' WHERE `user_id` = 114;

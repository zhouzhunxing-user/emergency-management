-- 每个机构 3 个班组，每组 3 名互不重复的值班员；补充更多演示人员。

DELETE FROM `emg_duty_group_member`;
DELETE FROM `emg_duty_group` WHERE `group_id` = 16;

UPDATE `emg_duty_group` SET `leader_id` = 102 WHERE `group_id` IN (1, 2, 3);
UPDATE `emg_duty_group` SET `leader_id` = 105 WHERE `group_id` IN (4, 5, 6);
UPDATE `emg_duty_group` SET `leader_id` = 108 WHERE `group_id` IN (7, 8, 9);
UPDATE `emg_duty_group` SET `leader_id` = 111 WHERE `group_id` IN (10, 11, 12);
UPDATE `emg_duty_group` SET `leader_id` = 114 WHERE `group_id` IN (13, 14, 15);

-- 每机构新增 8 名值班员，加上原有值班员共 9 名，密码统一 123456。
INSERT INTO `sys_user`
(`user_id`, `username`, `external_employee_no`, `password`, `nick_name`, `org_id`, `dept_id`, `phone`, `status`, `deleted`)
SELECT
    10000 + o.`org_id` * 1000 + n.`n`,
    CONCAT(o.`prefix`, '_o', LPAD(n.`n`, 2, '0')),
    CONCAT('EMP-', o.`prefix`, '-', LPAD(n.`n`, 2, '0')),
    '$2b$10$lcRfcRhzG8uVi9e4AJ/LE.FkkRXve6u/j6CW9Fne7ECegMjfqMoS2',
    CONCAT(o.`short_name`, '值班员', LPAD(n.`n`, 2, '0')),
    o.`org_id`,
    o.`org_id`,
    CONCAT('1390000', LPAD(o.`org_id` * 100 + n.`n`, 4, '0')),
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
    SELECT 2 AS n UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5
    UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9
) n;

INSERT INTO `sys_user_role` (`user_id`, `role_id`)
SELECT u.`user_id`, 2000 + u.`org_id` * 3
FROM `sys_user` u
WHERE u.`user_id` BETWEEN 10002 AND 15999
  AND u.`deleted` = 0;

INSERT INTO `emg_duty_group_member` (`group_id`, `user_id`, `sort_order`) VALUES
(1, 103, 1), (1, 11002, 2), (1, 11003, 3),
(2, 11004, 1), (2, 11005, 2), (2, 11006, 3),
(3, 11007, 1), (3, 11008, 2), (3, 11009, 3),
(4, 106, 1), (4, 12002, 2), (4, 12003, 3),
(5, 12004, 1), (5, 12005, 2), (5, 12006, 3),
(6, 12007, 1), (6, 12008, 2), (6, 12009, 3),
(7, 109, 1), (7, 13002, 2), (7, 13003, 3),
(8, 13004, 1), (8, 13005, 2), (8, 13006, 3),
(9, 13007, 1), (9, 13008, 2), (9, 13009, 3),
(10, 112, 1), (10, 14002, 2), (10, 14003, 3),
(11, 14004, 1), (11, 14005, 2), (11, 14006, 3),
(12, 14007, 1), (12, 14008, 2), (12, 14009, 3),
(13, 115, 1), (13, 15002, 2), (13, 15003, 3),
(14, 15004, 1), (14, 15005, 2), (14, 15006, 3),
(15, 15007, 1), (15, 15008, 2), (15, 15009, 3);

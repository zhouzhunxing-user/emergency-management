-- 四班三倒支持：班次拆为早/中/夜三段，每机构补第 4 班组及组长、组员，密码统一 123456。

UPDATE `emg_duty_shift`
SET `start_time` = '08:00:00', `end_time` = '16:00:00', `cross_day` = 0, `sort_order` = 1
WHERE `shift_name` = '白班' AND `deleted` = 0;

INSERT INTO `emg_duty_shift`
(`shift_id`, `org_id`, `shift_name`, `start_time`, `end_time`, `cross_day`, `sort_order`, `status`, `remark`, `deleted`)
SELECT 23 + t.`org_id`, t.`org_id`, '中班', '16:00:00', '00:00:00', 1, 2, 1, '四班三倒中班', 0
FROM (
    SELECT 1 AS org_id
    UNION ALL SELECT 2
    UNION ALL SELECT 3
    UNION ALL SELECT 4
    UNION ALL SELECT 5
) t
WHERE NOT EXISTS (
    SELECT 1 FROM `emg_duty_shift` s
    WHERE s.`org_id` = t.`org_id` AND s.`shift_name` = '中班' AND s.`deleted` = 0
);

UPDATE `emg_duty_shift`
SET `start_time` = '00:00:00', `end_time` = '08:00:00', `cross_day` = 0, `sort_order` = 3
WHERE `shift_name` = '夜班' AND `deleted` = 0;

UPDATE `emg_duty_shift`
SET `sort_order` = 4
WHERE `shift_name` = '备勤' AND `deleted` = 0;

-- 每机构新增第 4 名组长（*_leader04）。
INSERT INTO `sys_user`
(`user_id`, `username`, `external_employee_no`, `password`, `nick_name`, `org_id`, `dept_id`, `phone`, `status`, `deleted`)
SELECT
    15000 + o.`org_id` * 1000 + 4,
    CONCAT(o.`prefix`, '_leader04'),
    CONCAT('EMP-', o.`prefix`, '-LEADER-04'),
    '$2b$10$lcRfcRhzG8uVi9e4AJ/LE.FkkRXve6u/j6CW9Fne7ECegMjfqMoS2',
    CONCAT(o.`short_name`, '值班长04'),
    o.`org_id`,
    o.`org_id`,
    CONCAT('1390001', LPAD(o.`org_id` * 100 + 4, 4, '0')),
    1,
    0
FROM (
    SELECT 1 AS org_id, 'prov' AS prefix, '省厅' AS short_name
    UNION ALL SELECT 2, 'jt', '交投'
    UNION ALL SELECT 3, 'gs', '高速'
    UNION ALL SELECT 4, 'js', '京石'
    UNION ALL SELECT 5, 'sa', '石安'
) o;

-- 每机构新增 3 名值班员（*_o10 至 *_o12），供第 4 班组使用。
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
    SELECT 10 AS n UNION ALL SELECT 11 UNION ALL SELECT 12
) n;

INSERT INTO `sys_user_role` (`user_id`, `role_id`)
SELECT u.`user_id`, 2000 + u.`org_id` * 3
FROM `sys_user` u
WHERE u.`user_id` IN (
    11010, 11011, 11012,
    12010, 12011, 12012,
    13010, 13011, 13012,
    14010, 14011, 14012,
    15010, 15011, 15012,
    16004, 17004, 18004, 19004, 20004
)
  AND u.`deleted` = 0;

INSERT INTO `sys_user_role` (`user_id`, `role_id`)
SELECT u.`user_id`, 2001 + u.`org_id` * 3
FROM `sys_user` u
WHERE u.`user_id` IN (16004, 17004, 18004, 19004, 20004)
  AND u.`deleted` = 0;

INSERT INTO `emg_duty_group`
(`group_id`, `org_id`, `group_name`, `leader_id`, `sort_order`, `status`, `remark`, `deleted`)
SELECT 15 + t.`org_id`, t.`org_id`, '监控四组', 15000 + t.`org_id` * 1000 + 4, 4, 1, '四班三倒第四班组', 0
FROM (
    SELECT 1 AS org_id
    UNION ALL SELECT 2
    UNION ALL SELECT 3
    UNION ALL SELECT 4
    UNION ALL SELECT 5
) t;

INSERT INTO `emg_duty_group_member` (`group_id`, `user_id`, `sort_order`) VALUES
(16, 16004, 1), (16, 11010, 2), (16, 11011, 3), (16, 11012, 4),
(17, 17004, 1), (17, 12010, 2), (17, 12011, 3), (17, 12012, 4),
(18, 18004, 1), (18, 13010, 2), (18, 13011, 3), (18, 13012, 4),
(19, 19004, 1), (19, 14010, 2), (19, 14011, 3), (19, 14012, 4),
(20, 20004, 1), (20, 15010, 2), (20, 15011, 3), (20, 15012, 4);

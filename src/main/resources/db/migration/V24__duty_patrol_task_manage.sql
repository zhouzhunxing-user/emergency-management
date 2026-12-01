-- 日常巡查增加新建任务和分配任务按钮，仅值班长与管理员可用。
INSERT INTO `sys_menu`
(`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`, `is_cache`)
VALUES
(2301, 23, 2, '新建巡查任务', 'F', NULL, NULL, 'emg:duty:patrol:create', NULL, 0, 1, 0),
(2302, 23, 3, '分配巡查任务', 'F', NULL, NULL, 'emg:duty:patrol:assign', NULL, 0, 1, 0);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`deleted` = 0
  AND r.`status` = 1
  AND r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER')
  AND m.`menu_id` IN (2301, 2302);

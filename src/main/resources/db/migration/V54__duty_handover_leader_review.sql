-- 交接审核开放给值班长：审核人仍须为交接双方以外的第三方，保证夜班无管理员时交接不被卡住。
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, 2405
FROM `sys_role` r
WHERE r.`deleted` = 0
  AND r.`status` = 1
  AND r.`role_code` = 'DUTY_LEADER'
  AND NOT EXISTS (
    SELECT 1 FROM `sys_role_menu` rm
    WHERE rm.`role_id` = r.`role_id` AND rm.`menu_id` = 2405
  );

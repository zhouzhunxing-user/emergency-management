-- 各级管理员拥有本机构全部菜单与按钮权限；数据仍按 JWT 当前机构隔离。
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`deleted` = 0
  AND r.`status` = 1
  AND r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN')
  AND m.`deleted` = 0
  AND m.`status` = 1;

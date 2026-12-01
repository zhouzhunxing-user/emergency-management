-- 审计日志挂在「系统管理」目录下，值班长只有子菜单没有父目录时菜单树会被丢弃，这里补授目录本身。
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, 60
FROM `sys_role` r
WHERE r.`role_code` = 'DUTY_LEADER'
  AND r.`deleted` = 0
  AND r.`status` = 1
  AND NOT EXISTS (
    SELECT 1 FROM `sys_role_menu` rm
    WHERE rm.`role_id` = r.`role_id` AND rm.`menu_id` = 60
  );

-- 值班员侧栏按原型口径收敛为：工作台 / 信息记录 / 通信受理 / 日常巡查。
-- 回收值班员对「考勤管理」菜单及其按钮的授权；值班长、管理员保留考勤查看与异常处理。

DELETE rm
FROM `sys_role_menu` rm
INNER JOIN `sys_role` r ON r.`role_id` = rm.`role_id`
INNER JOIN `sys_menu` m ON m.`menu_id` = rm.`menu_id`
WHERE r.`role_code` = 'DUTY_OPERATOR'
  AND r.`deleted` = 0
  AND (m.`menu_id` = 18 OR m.`parent_id` = 18);

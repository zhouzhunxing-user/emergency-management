-- WP-14 权限补齐：人员导出、车辆导出、调拨异常登记、预案匹配、案例导出。

INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
VALUES (7336, 7310, 36, '导出应急人员', 'F', 'resource:staff:export', 0, 1),
       (7344, 7310, 44, '导出运输车辆', 'F', 'resource:transport:export', 0, 1),
       (7368, 7320, 68, '登记调拨异常', 'F', 'resource:transfer:exception', 0, 1),
       (7444, 7440, 14, '导出案例', 'F', 'plan:case:export', 0, 1),
       (7445, 7440, 15, '预案匹配', 'F', 'plan:event:match', 0, 1);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id
FROM `sys_role` r
         JOIN `sys_menu` m
WHERE r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN')
  AND m.menu_id IN (7336, 7344, 7368, 7444, 7445)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id
FROM `sys_role` r
         JOIN `sys_menu` m
WHERE r.role_code = 'DUTY_LEADER'
  AND m.menu_id IN (7336, 7344, 7368, 7444, 7445)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id
FROM `sys_role` r
         JOIN `sys_menu` m
WHERE r.role_code = 'DUTY_OPERATOR'
  AND m.menu_id IN (7368, 7445)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);

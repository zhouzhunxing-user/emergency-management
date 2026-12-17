-- 应急值守模块（日常巡查、保障任务、收发文、通信处理）逻辑删除按钮权限与默认角色授权

INSERT INTO sys_menu (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
SELECT 7206, 7200, 6, '删除保障任务', 'F', 'emg:duty:assurance:delete', 0, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE menu_id = 7206 OR perms = 'emg:duty:assurance:delete');

INSERT INTO sys_menu (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
SELECT 7801, 23, 10, '删除巡查任务', 'F', 'emg:duty:patrol:delete', 0, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE menu_id = 7801 OR perms = 'emg:duty:patrol:delete');

INSERT INTO sys_menu (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
SELECT 7802, 19, 12, '删除收发文', 'F', 'emg:duty:document:delete', 0, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE menu_id = 7802 OR perms = 'emg:duty:document:delete');

INSERT INTO sys_menu (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
SELECT 7803, 22, 20, '删除来电记录', 'F', 'emg:duty:comm:delete', 0, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE menu_id = 7803 OR perms = 'emg:duty:comm:delete');

INSERT INTO sys_menu (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
SELECT 7804, 22, 21, '删除客服工单', 'F', 'emg:duty:complaint:delete', 0, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE menu_id = 7804 OR perms = 'emg:duty:complaint:delete');

INSERT INTO sys_menu (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
SELECT 7805, 22, 22, '删除转接任务', 'F', 'emg:duty:transfer:delete', 0, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE menu_id = 7805 OR perms = 'emg:duty:transfer:delete');

-- 授予系统管理员、业务管理员、值班领导（不授予普通值班员 DUTY_OPERATOR）
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
FROM sys_role r
JOIN sys_menu m ON m.menu_id IN (7206, 7801, 7802, 7803, 7804, 7805)
WHERE r.deleted = 0
  AND r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER');

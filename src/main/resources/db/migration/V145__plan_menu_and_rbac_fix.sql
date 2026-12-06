-- 批 3C (P-10)：修正预案模块按钮菜单父级与可见性，补齐存量值班员模板查看权限（对齐 OrgRoleBaseline）。
-- 纯菜单/角色幂等语句，零表结构变更，可重复执行。

-- 1. 预案匹配（plan:event:match）归位到「方案生成(7430)」下并在角色权限树中可见
UPDATE `sys_menu`
SET `parent_id` = 7430, `sort_order` = 7, `visible` = 1
WHERE `menu_id` = 7445;

-- 2. 维护演练计划（plan:drill:edit）归位到「预案库(7400)」下（演练管理页签在预案库内）
UPDATE `sys_menu`
SET `parent_id` = 7400, `sort_order` = 10, `visible` = 1
WHERE `menu_id` = 7443;

-- 3. 存量 DUTY_OPERATOR 补齐 7410（预案模板查看 plan:template:list），与 OrgRoleBaseline 保持一致
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, 7410
FROM `sys_role` r
WHERE r.role_code = 'DUTY_OPERATOR'
  AND EXISTS (SELECT 1 FROM `sys_menu` m WHERE m.menu_id = 7410)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = 7410);

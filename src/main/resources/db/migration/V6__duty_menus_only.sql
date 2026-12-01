-- 当前阶段只启用智能应急值守业务菜单，其余四个业务模块保留结构但停用。
UPDATE `sys_menu`
SET `status` = 0,
    `visible` = 0
WHERE `menu_id` IN (20, 30, 40, 50)
   OR `parent_id` IN (20, 30, 40, 50)
   OR `parent_id` IN (
       21, 22, 23, 24, 25,
       31, 32, 33, 34,
       41, 42, 43, 44, 45, 46,
       51, 52, 53, 54, 55
   );

-- 停用菜单不再授予任何角色，避免旧角色继续保留不可用权限点。
DELETE `rm`
FROM `sys_role_menu` `rm`
INNER JOIN `sys_menu` `m` ON `m`.`menu_id` = `rm`.`menu_id`
WHERE `m`.`status` = 0;

-- 仅保留已开发页面可授权：应急值守当前只上线信息记录。
-- 未开发页面及其按钮保留菜单结构，但停用并回收已有角色授权。

UPDATE `sys_menu`
SET `status` = 0,
    `visible` = 0
WHERE `menu_id` IN (11, 12, 14, 15, 16)
   OR `parent_id` IN (11, 12, 14, 15, 16)
   OR `menu_id` IN (1203, 1204, 1205);

DELETE `rm`
FROM `sys_role_menu` `rm`
INNER JOIN `sys_menu` `m` ON `m`.`menu_id` = `rm`.`menu_id`
WHERE `m`.`status` = 0;

-- 信息记录写按钮只能授予值班员；系统管理员和值班长保持只读。
DELETE FROM `sys_role_menu`
WHERE `menu_id` IN (1200, 1201, 1202)
  AND `role_id` IN (1, 3);

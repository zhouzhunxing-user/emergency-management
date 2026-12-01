-- 清空五个业务模块的页面和按钮，仅保留模块目录，等待重新梳理菜单。
-- 模块目录暂时停用，功能点分析和页面开发完成后再按新菜单启用。

DELETE `rm`
FROM `sys_role_menu` `rm`
INNER JOIN `sys_menu` `m` ON `m`.`menu_id` = `rm`.`menu_id`
WHERE `m`.`parent_id` IN (10, 20, 30, 40, 50)
   OR `m`.`parent_id` IN (11, 12, 13, 14, 15, 16,
                          21, 22, 23, 24, 25,
                          31, 32, 33, 34,
                          41, 42, 43, 44, 45, 46,
                          51, 52, 53, 54, 55);

DELETE FROM `sys_role_menu`
WHERE `menu_id` IN (10, 20, 30, 40, 50);

DELETE FROM `sys_menu`
WHERE `parent_id` IN (11, 12, 13, 14, 15, 16,
                      21, 22, 23, 24, 25,
                      31, 32, 33, 34,
                      41, 42, 43, 44, 45, 46,
                      51, 52, 53, 54, 55);

DELETE FROM `sys_menu`
WHERE `parent_id` IN (10, 20, 30, 40, 50);

UPDATE `sys_menu`
SET `status` = 0,
    `visible` = 0
WHERE `menu_id` IN (10, 20, 30, 40, 50);

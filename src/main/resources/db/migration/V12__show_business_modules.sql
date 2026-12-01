-- 保留并显示五个业务模块目录，作为建设中骨架。
-- 目录本身不承载页面和权限，页面菜单待功能分析后重新创建。

UPDATE `sys_menu`
SET `status` = 1,
    `visible` = 1
WHERE `menu_id` IN (10, 20, 30, 40, 50);

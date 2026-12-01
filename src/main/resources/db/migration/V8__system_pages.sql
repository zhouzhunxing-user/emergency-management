-- 将已开发的系统管理页面接入动态菜单，并统一系统管理菜单排序。

UPDATE `sys_menu`
SET `component` = 'system/UserManagementView',
    `icon` = 'User',
    `sort_order` = 1
WHERE `menu_id` = 61;

UPDATE `sys_menu`
SET `icon` = 'OfficeBuilding',
    `sort_order` = 2
WHERE `menu_id` = 62;

UPDATE `sys_menu`
SET `component` = 'system/DeptManagementView',
    `icon` = 'Grid',
    `sort_order` = 3
WHERE `menu_id` = 66;

UPDATE `sys_menu`
SET `component` = 'system/RoleManagementView',
    `icon` = 'Avatar',
    `sort_order` = 4
WHERE `menu_id` = 63;

UPDATE `sys_menu`
SET `component` = 'system/MenuManagementView',
    `icon` = 'Menu',
    `sort_order` = 5
WHERE `menu_id` = 64;

UPDATE `sys_menu`
SET `component` = 'system/DictManagementView',
    `icon` = 'Collection',
    `sort_order` = 6
WHERE `menu_id` = 65;

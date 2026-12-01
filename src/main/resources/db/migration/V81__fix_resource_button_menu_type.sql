-- 修正资源模块按钮菜单类型：系统按 M/F 加载权限，V76 误用 B 导致按钮权限不生效。

UPDATE `sys_menu`
SET `menu_type` = 'F'
WHERE `menu_id` BETWEEN 7301 AND 7399
  AND `menu_type` = 'B';

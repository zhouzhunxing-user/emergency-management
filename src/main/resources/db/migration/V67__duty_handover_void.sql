-- 交接单作废按钮：作废后交接事项可重新汇总，已签字归档的不能作废。
-- 只授给拥有“审核交接”按钮的角色（当前基线为值班长），管理员保持查看/导出。
INSERT INTO `sys_menu`
(`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`, `is_cache`)
VALUES
(2406, 24, 7, '作废交接', 'F', NULL, NULL, 'emg:duty:handover:void', NULL, 0, 1, 0);

INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT DISTINCT `rm`.`role_id`, 2406 FROM `sys_role_menu` `rm` WHERE `rm`.`menu_id` = 2405;

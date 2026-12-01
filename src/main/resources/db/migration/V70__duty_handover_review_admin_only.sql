-- 交接单审核收口：审核属于主管复核动作，只给管理员。
-- 值班长保留发起、签字、指派；不再参与审核，避免平级互审。
DELETE `rm` FROM `sys_role_menu` `rm`
JOIN `sys_role` `r` ON `r`.`role_id` = `rm`.`role_id`
JOIN `sys_menu` `m` ON `m`.`menu_id` = `rm`.`menu_id`
WHERE `r`.`deleted` = 0 AND `r`.`role_code` = 'DUTY_LEADER'
  AND `m`.`perms` = 'emg:duty:handover:review';

INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT `r`.`role_id`, `m`.`menu_id`
FROM `sys_role` `r`
JOIN `sys_menu` `m` ON `m`.`perms` = 'emg:duty:handover:review' AND `m`.`deleted` = 0 AND `m`.`status` = 1
WHERE `r`.`deleted` = 0 AND `r`.`role_code` IN ('BUSINESS_ADMIN', 'SYS_ADMIN');

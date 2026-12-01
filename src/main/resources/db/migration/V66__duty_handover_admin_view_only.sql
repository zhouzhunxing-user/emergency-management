-- 交接班办理按钮收口：交接班只能由值班长办理。
-- 管理员（含系统管理员）只保留查看与导出，发起、审核、签字、指派、删除一律解绑。
DELETE `rm` FROM `sys_role_menu` `rm`
JOIN `sys_role` `r` ON `r`.`role_id` = `rm`.`role_id`
JOIN `sys_menu` `m` ON `m`.`menu_id` = `rm`.`menu_id`
WHERE `r`.`deleted` = 0 AND `r`.`role_code` IN ('BUSINESS_ADMIN', 'SYS_ADMIN')
  AND `m`.`perms` IN (
      'emg:duty:handover:create',
      'emg:duty:handover:review',
      'emg:duty:handover:sign',
      'emg:duty:handover:assign',
      'emg:duty:handover:delete'
  );

-- 批 2C：清理应急资源 5 条默认通知规则中的旧角色名硬编码，统一改由业务按动态权限码下发接收人。
UPDATE `emg_duty_notice_rule`
SET `receiver_roles` = NULL
WHERE `org_id` = 0
  AND `scene_code` IN (
    'RESOURCE_CERT_EXPIRING',
    'RESOURCE_STOCK_APPROVAL',
    'RESOURCE_TRANSFER_APPROVAL',
    'RESOURCE_CHECK_DIFF',
    'RESOURCE_CHECK_TASK'
  );

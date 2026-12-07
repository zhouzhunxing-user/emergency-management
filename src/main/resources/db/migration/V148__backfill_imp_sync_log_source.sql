-- 补全批 5A 存量手工导入日志（批次号前缀为 IMP-）的来源标记，避免升级前旧导入继续显示为外部实时推送
UPDATE `emg_integration_sync_log`
SET `source` = 'IMPORT'
WHERE `source` = 'PUSH' AND `batch_no` LIKE 'IMP-%';

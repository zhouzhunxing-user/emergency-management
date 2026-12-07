-- 批 5A：外部接入同步/出站日志补机构隔离与来源区分（PUSH/IMPORT），禁止手工导入伪装成已接入

-- 1. 入站同步日志补 org_id 与 source（PUSH=外部实时推送 / IMPORT=手工表格导入）
ALTER TABLE `emg_integration_sync_log`
    ADD COLUMN `org_id` bigint DEFAULT NULL COMMENT '归属机构ID（空表示平台级）' AFTER `log_id`,
    ADD COLUMN `source` varchar(20) NOT NULL DEFAULT 'PUSH' COMMENT '来源 PUSH/IMPORT' AFTER `capability`,
    ADD KEY `idx_integration_sync_org_cap` (`org_id`, `capability`, `source`, `log_id`);

-- 历史批次号带 IMPORT- 的存量记录回填为 IMPORT，避免升级后继续伪装 LIVE
UPDATE `emg_integration_sync_log`
SET `source` = 'IMPORT'
WHERE `batch_no` LIKE 'IMPORT-%' OR `batch_no` LIKE 'HIST-%';

-- 2. 出站调用日志补 org_id，支持按机构隔离查看出站记录
ALTER TABLE `emg_integration_outbound_log`
    ADD COLUMN `org_id` bigint DEFAULT NULL COMMENT '归属机构ID（空表示平台级）' AFTER `log_id`,
    ADD KEY `idx_integration_outbound_org_cap` (`org_id`, `capability`, `log_id`);

-- 资源共享记录结构化：补充平台内接收机构与共享物资ID列表，支撑接收方双向签收闭环。
-- 1) 新增 target_org_id（外部单位为 NULL）与 material_ids 列及索引；
-- 2) 历史数据按接收方名称精确命中本机构之外启用机构时回填 target_org_id，避免误匹配外部单位。

ALTER TABLE `emg_resource_share_record`
    ADD COLUMN `target_org_id` BIGINT DEFAULT NULL COMMENT '平台内接收机构ID（外部单位为NULL）' AFTER `target`,
    ADD COLUMN `material_ids` VARCHAR(500) DEFAULT NULL COMMENT '共享物资ID列表（逗号分隔）' AFTER `scope`,
    ADD KEY `idx_resource_share_record_target_org` (`target_org_id`);

UPDATE `emg_resource_share_record` `r`
    INNER JOIN `sys_org` `o` ON `o`.`org_name` = `r`.`target`
SET `r`.`target_org_id` = `o`.`org_id`
WHERE `o`.`deleted` = 0
  AND `o`.`status` = 1
  AND `o`.`org_id` <> `r`.`org_id`
  AND `r`.`target_org_id` IS NULL;

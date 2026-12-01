-- 跨机构调拨：调出机构、调入机构与调入方物资关联。

ALTER TABLE `emg_resource_transfer`
    ADD COLUMN `from_org_id` bigint DEFAULT NULL COMMENT '调出机构ID' AFTER `org_id`,
    ADD COLUMN `to_org_id` bigint DEFAULT NULL COMMENT '调入机构ID' AFTER `from_org_id`,
    ADD COLUMN `to_material_id` bigint DEFAULT NULL COMMENT '调入机构物资ID' AFTER `material_id`;

UPDATE `emg_resource_transfer`
SET `from_org_id` = `org_id`, `to_org_id` = `org_id`
WHERE `from_org_id` IS NULL OR `to_org_id` IS NULL;

-- 演示一条跨机构调拨（京石公司 → 石安公司），保留待审批以便验证完整流程。
UPDATE `emg_resource_transfer`
SET `to_org_id` = 5,
    `to_location` = '石安公司邯郸仓库（跨机构支援）'
WHERE `transfer_no` = 'DB-20261201-003';

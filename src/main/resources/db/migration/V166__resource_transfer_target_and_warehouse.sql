-- 应急物资调拨去向结构化：区分「调入仓库」与「具体地点」两种去向，并记录调出仓库。
-- 1) 新增 target_type 与 from_warehouse_id 列及索引；
-- 2) 历史数据幂等回填：调出仓库按物资当前所属仓库回填，已带接收仓库的历史单归一为仓库去向。

ALTER TABLE `emg_resource_transfer`
    ADD COLUMN `target_type` VARCHAR(16) NOT NULL DEFAULT 'LOCATION'
        COMMENT '目标去向类型：WAREHOUSE-调入仓库 / LOCATION-具体地点' AFTER `to_location`,
    ADD COLUMN `from_warehouse_id` BIGINT NULL COMMENT '调出仓库ID' AFTER `material_id`,
    ADD INDEX `idx_transfer_from_warehouse` (`from_warehouse_id`),
    ADD INDEX `idx_transfer_target_type` (`target_type`);

UPDATE `emg_resource_transfer` `t`
    INNER JOIN `emg_resource_material` `m` ON `m`.`material_id` = `t`.`material_id`
SET `t`.`from_warehouse_id` = `m`.`warehouse_id`
WHERE `t`.`deleted` = 0
  AND `t`.`from_warehouse_id` IS NULL
  AND `m`.`deleted` = 0;

UPDATE `emg_resource_transfer`
SET `target_type` = 'WAREHOUSE'
WHERE `deleted` = 0
  AND `receive_warehouse_id` IS NOT NULL
  AND `target_type` <> 'WAREHOUSE';

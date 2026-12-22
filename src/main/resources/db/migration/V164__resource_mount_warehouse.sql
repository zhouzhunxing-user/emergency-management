-- 应急资源空间定位模型重构：确立仓库为唯一空间坐标锚点。
-- 1) 应急机构、救援队伍、运输车辆、应急专家统一通过 warehouse_id 挂载到仓库；
-- 2) 保留历史 longitude / latitude 物理列以兼容历史脚本，不再作为资源总览上图坐标来源；
-- 3) 历史/演示数据按同机构启用仓库幂等回填：有经纬度优先，其次按与台账原坐标的距离最近。

ALTER TABLE `emg_resource_emergency_org`
    ADD COLUMN `warehouse_id` BIGINT NULL COMMENT '挂载仓库ID' AFTER `org_id`,
    ADD KEY `idx_emergency_org_warehouse` (`warehouse_id`);

ALTER TABLE `emg_resource_rescue_team`
    ADD COLUMN `warehouse_id` BIGINT NULL COMMENT '挂载仓库ID' AFTER `emergency_org_id`,
    ADD KEY `idx_rescue_team_warehouse` (`warehouse_id`);

ALTER TABLE `emg_resource_transport_vehicle`
    ADD COLUMN `warehouse_id` BIGINT NULL COMMENT '挂载仓库ID' AFTER `company_id`,
    ADD KEY `idx_transport_vehicle_warehouse` (`warehouse_id`);

ALTER TABLE `emg_resource_expert`
    ADD COLUMN `warehouse_id` BIGINT NULL COMMENT '挂载仓库ID' AFTER `org_id`,
    ADD KEY `idx_expert_warehouse` (`warehouse_id`);

-- 应急机构：按同机构启用仓库回填，有坐标优先，双方均有坐标时取距离最近的仓库
UPDATE `emg_resource_emergency_org` `t`
SET `t`.`warehouse_id` = (
    SELECT `w`.`warehouse_id`
    FROM `emg_resource_warehouse` `w`
    WHERE `w`.`org_id` = `t`.`org_id`
      AND `w`.`deleted` = 0
      AND (`w`.`status` IS NULL OR `w`.`status` = 1)
    ORDER BY (`w`.`longitude` IS NULL OR `w`.`latitude` IS NULL) ASC,
             CASE
                 WHEN `w`.`longitude` IS NOT NULL AND `w`.`latitude` IS NOT NULL
                     AND `t`.`longitude` IS NOT NULL AND `t`.`latitude` IS NOT NULL
                     THEN POW(`w`.`longitude` - `t`.`longitude`, 2) + POW(`w`.`latitude` - `t`.`latitude`, 2)
                 ELSE 0
                 END ASC,
             `w`.`warehouse_id` ASC
    LIMIT 1
)
WHERE `t`.`deleted` = 0
  AND `t`.`warehouse_id` IS NULL;

-- 救援队伍：同上回填口径
UPDATE `emg_resource_rescue_team` `t`
SET `t`.`warehouse_id` = (
    SELECT `w`.`warehouse_id`
    FROM `emg_resource_warehouse` `w`
    WHERE `w`.`org_id` = `t`.`org_id`
      AND `w`.`deleted` = 0
      AND (`w`.`status` IS NULL OR `w`.`status` = 1)
    ORDER BY (`w`.`longitude` IS NULL OR `w`.`latitude` IS NULL) ASC,
             CASE
                 WHEN `w`.`longitude` IS NOT NULL AND `w`.`latitude` IS NOT NULL
                     AND `t`.`longitude` IS NOT NULL AND `t`.`latitude` IS NOT NULL
                     THEN POW(`w`.`longitude` - `t`.`longitude`, 2) + POW(`w`.`latitude` - `t`.`latitude`, 2)
                 ELSE 0
                 END ASC,
             `w`.`warehouse_id` ASC
    LIMIT 1
)
WHERE `t`.`deleted` = 0
  AND `t`.`warehouse_id` IS NULL;

-- 运输车辆：同上回填口径
UPDATE `emg_resource_transport_vehicle` `t`
SET `t`.`warehouse_id` = (
    SELECT `w`.`warehouse_id`
    FROM `emg_resource_warehouse` `w`
    WHERE `w`.`org_id` = `t`.`org_id`
      AND `w`.`deleted` = 0
      AND (`w`.`status` IS NULL OR `w`.`status` = 1)
    ORDER BY (`w`.`longitude` IS NULL OR `w`.`latitude` IS NULL) ASC,
             CASE
                 WHEN `w`.`longitude` IS NOT NULL AND `w`.`latitude` IS NOT NULL
                     AND `t`.`longitude` IS NOT NULL AND `t`.`latitude` IS NOT NULL
                     THEN POW(`w`.`longitude` - `t`.`longitude`, 2) + POW(`w`.`latitude` - `t`.`latitude`, 2)
                 ELSE 0
                 END ASC,
             `w`.`warehouse_id` ASC
    LIMIT 1
)
WHERE `t`.`deleted` = 0
  AND `t`.`warehouse_id` IS NULL;

-- 应急专家：专家无自身坐标，按同机构启用仓库「有坐标优先 + 主键升序」回填
UPDATE `emg_resource_expert` `t`
SET `t`.`warehouse_id` = (
    SELECT `w`.`warehouse_id`
    FROM `emg_resource_warehouse` `w`
    WHERE `w`.`org_id` = `t`.`org_id`
      AND `w`.`deleted` = 0
      AND (`w`.`status` IS NULL OR `w`.`status` = 1)
    ORDER BY (`w`.`longitude` IS NULL OR `w`.`latitude` IS NULL) ASC,
             `w`.`warehouse_id` ASC
    LIMIT 1
)
WHERE `t`.`deleted` = 0
  AND `t`.`warehouse_id` IS NULL;

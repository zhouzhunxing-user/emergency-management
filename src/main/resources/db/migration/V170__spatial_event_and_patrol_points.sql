-- 空间体系延伸：突发事件区域坐标、视频巡查点位坐标与现场巡查标准点位台账。
-- 1) emg_plan_event 补充标准区域关联与事发经纬度，并按同机构优先、全省通用兜底回填历史事件区域；
-- 2) emg_duty_patrol_camera 补充可选挂载仓库与点位经纬度；
-- 3) 新建现场巡查标准点位表 emg_duty_patrol_point；
-- 4) 巡查计划与巡查任务补充标准点位关联。

ALTER TABLE `emg_plan_event`
    ADD COLUMN `region_id` bigint DEFAULT NULL COMMENT '关联标准区域ID（emg_visual_region）' AFTER `region`,
    ADD COLUMN `longitude` decimal(10, 6) DEFAULT NULL COMMENT '事发经度' AFTER `region_id`,
    ADD COLUMN `latitude` decimal(10, 6) DEFAULT NULL COMMENT '事发纬度' AFTER `longitude`,
    ADD KEY `idx_plan_event_region_id` (`region_id`);

-- 历史事件回填：先按同机构精确匹配区域名称
UPDATE `emg_plan_event` `e`
    INNER JOIN `emg_visual_region` `r`
        ON `r`.`org_id` = `e`.`org_id`
        AND `r`.`region_name` = `e`.`region`
        AND `r`.`deleted` = 0
SET `e`.`region_id` = `r`.`region_id`
WHERE `e`.`deleted` = 0
  AND `e`.`region_id` IS NULL;

-- 再按全省通用区域兜底回填仍然为空的历史事件
UPDATE `emg_plan_event` `e`
    INNER JOIN `emg_visual_region` `r`
        ON `r`.`org_id` = 0
        AND `r`.`region_name` = `e`.`region`
        AND `r`.`deleted` = 0
SET `e`.`region_id` = `r`.`region_id`
WHERE `e`.`deleted` = 0
  AND `e`.`region_id` IS NULL;

ALTER TABLE `emg_duty_patrol_camera`
    ADD COLUMN `warehouse_id` bigint DEFAULT NULL COMMENT '可选挂载仓库ID' AFTER `connection_status`,
    ADD COLUMN `longitude` decimal(10, 6) DEFAULT NULL COMMENT '点位经度' AFTER `warehouse_id`,
    ADD COLUMN `latitude` decimal(10, 6) DEFAULT NULL COMMENT '点位纬度' AFTER `longitude`;

CREATE TABLE IF NOT EXISTS `emg_duty_patrol_point` (
    `point_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`       bigint       NOT NULL COMMENT '所属机构ID',
    `point_name`   varchar(200) NOT NULL COMMENT '点位名称',
    `point_type`   varchar(20)  NOT NULL DEFAULT 'FIELD' COMMENT 'FIELD现场点位/FACILITY设施仓库',
    `warehouse_id` bigint       DEFAULT NULL COMMENT '可选挂载仓库ID',
    `address`      varchar(200) DEFAULT NULL COMMENT '详细地址或桩号',
    `longitude`    decimal(10, 6) DEFAULT NULL COMMENT '经度',
    `latitude`     decimal(10, 6) DEFAULT NULL COMMENT '纬度',
    `status`       int          NOT NULL DEFAULT 1 COMMENT '状态：1启用，0停用',
    `remark`       varchar(300) DEFAULT NULL COMMENT '备注',
    `create_by`    bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`    bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`point_id`) USING BTREE,
    KEY `idx_duty_patrol_point_org` (`org_id`, `status`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-现场巡查标准点位';

ALTER TABLE `emg_duty_patrol_plan`
    ADD COLUMN `point_id` bigint DEFAULT NULL COMMENT '关联标准巡查点位ID' AFTER `point_name`,
    ADD KEY `idx_patrol_plan_point` (`point_id`);

ALTER TABLE `emg_duty_patrol_task`
    ADD COLUMN `point_id` bigint DEFAULT NULL COMMENT '关联标准巡查点位ID' AFTER `point_name`,
    ADD KEY `idx_patrol_task_point` (`point_id`);

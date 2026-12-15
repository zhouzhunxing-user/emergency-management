-- 应急资源台账业务边界对齐：
-- 1) 救援队伍增加所属应急机构关联字段；
-- 2) 修正应急机构与救援队伍重名重复的演示数据，并回填队伍归属；
-- 3) 修正应急运力演示数据，回归客货运输/固定班线旅游客车定位，避免与救援队伍人员重名。

-- 1. 救援队伍增加所属应急机构
ALTER TABLE `emg_resource_rescue_team`
    ADD COLUMN `emergency_org_id` BIGINT NULL COMMENT '所属应急机构ID' AFTER `org_id`,
    ADD INDEX `idx_rescue_team_emergency_org` (`emergency_org_id`);

-- 2. 修正机构与队伍重名的演示数据（平滑更新，不删记录防断链）
UPDATE `emg_resource_emergency_org`
SET `org_name` = '交投集团应急指挥中心',
    `org_type` = '指挥机构',
    `leader_title` = '主任',
    `duties` = '集团应急综合指挥、统筹协调与跨路段调度'
WHERE `emergency_org_id` = 5
  AND `org_id` = 2
  AND `data_source` = 'DEMO';

UPDATE `emg_resource_emergency_org`
SET `org_name` = '石安公司养护应急中心',
    `org_type` = '养护单位',
    `leader_title` = '主任',
    `duties` = '石安段主线养护管理、应急抢险统筹'
WHERE `emergency_org_id` = 9
  AND `org_id` = 5
  AND `data_source` = 'DEMO';

-- 回填演示救援队伍的所属应急机构（仅空值回填）
UPDATE `emg_resource_rescue_team` SET `emergency_org_id` = 2 WHERE `team_id` = 1 AND `emergency_org_id` IS NULL;
UPDATE `emg_resource_rescue_team` SET `emergency_org_id` = 5 WHERE `team_id` = 2 AND `emergency_org_id` IS NULL;
UPDATE `emg_resource_rescue_team` SET `emergency_org_id` = 6 WHERE `team_id` = 3 AND `emergency_org_id` IS NULL;
UPDATE `emg_resource_rescue_team` SET `emergency_org_id` = 7 WHERE `team_id` = 4 AND `emergency_org_id` IS NULL;
UPDATE `emg_resource_rescue_team` SET `emergency_org_id` = 9 WHERE `team_id` = 5 AND `emergency_org_id` IS NULL;

-- 3. 修正应急运力演示数据
UPDATE `emg_resource_transport_company`
SET `company_name` = '河北高速应急客货运输有限公司',
    `company_type` = '客货运输',
    `routes` = '石家庄—全省高速干线 应急调配'
WHERE `company_id` = 1;

UPDATE `emg_resource_transport_company`
SET `company_name` = '交投集团应急客运旅游公司',
    `company_type` = '固定班线旅游客车',
    `routes` = '石家庄—保定 / 衡水 每日4班'
WHERE `company_id` = 2;

UPDATE `emg_resource_transport_company`
SET `company_name` = '邯郸路桥应急货运公司',
    `company_type` = '客货运输',
    `routes` = '邯郸—石家庄 应急物资专线'
WHERE `company_id` = 3;

UPDATE `emg_resource_transport_company`
SET `company_name` = '保定京石应急客货运输公司',
    `company_type` = '固定班线旅游客车',
    `routes` = '保定—石家庄 / 定州 每日6班'
WHERE `company_id` = 4;

UPDATE `emg_resource_transport_company`
SET `company_name` = '邢台顺达公路运输公司',
    `company_type` = '客货运输',
    `routes` = '邢台—邯郸 / 石家庄 货运班线'
WHERE `company_id` = 5;

UPDATE `emg_resource_transport_vehicle`
SET `vehicle_type` = '大型应急客车', `capacity` = '50座'
WHERE `vehicle_id` = 1;

UPDATE `emg_resource_transport_vehicle`
SET `vehicle_type` = '厢式物资运输车', `capacity` = '20t'
WHERE `vehicle_id` = 2;

UPDATE `emg_resource_transport_vehicle`
SET `vehicle_type` = '固定班线旅游客车', `capacity` = '45座'
WHERE `vehicle_id` = 3;

UPDATE `emg_resource_transport_vehicle`
SET `vehicle_type` = '重型平板运输车', `capacity` = '30t'
WHERE `vehicle_id` = 4;

UPDATE `emg_resource_transport_vehicle`
SET `vehicle_type` = '应急客运大巴', `capacity` = '45座', `driver` = '赵建明'
WHERE `vehicle_id` = 5;

UPDATE `emg_resource_transport_vehicle`
SET `vehicle_type` = '高栏物资运输车', `capacity` = '15t'
WHERE `vehicle_id` = 6;

UPDATE `emg_resource_transport_vehicle`
SET `vehicle_type` = '厢式应急物资车', `capacity` = '18t'
WHERE `org_id` = 4 AND `plate` = '冀A·E4102';

UPDATE `emg_resource_transport_driver`
SET `driver_name` = '赵建明'
WHERE `driver_id` = 5;

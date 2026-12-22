-- 应急资源仓库与挂载资源演示数据扩充：
-- 1) 为京石公司（org_id=4）沿京港澳高速增补 4 个仓库，坐标覆盖石家庄、保定、邢台、涿州；
-- 2) 按仓补齐物资台账与应急机构、救援队伍、运输车辆、应急专家，使仓库锚点与各资源图层均有可视化数据；
-- 3) 全部写入以「机构 + 名称」为自然键判重，重复执行不会产生重复数据；不修改任何历史迁移脚本。

SET @org_id := 4;

-- ------------------------------------------------------------------ 仓库
INSERT INTO `emg_resource_warehouse`
    (`org_id`, `warehouse_name`, `warehouse_type`, `address`, `longitude`, `latitude`,
     `area`, `used_area`, `manager`, `phone`, `iot_status`, `last_sync`, `status`)
SELECT @org_id, '京石公司石家庄北库', '综合仓库', '石家庄市长安区胜利北街 88 号', 114.510000, 38.070000,
       3200.00, 1860.00, '王海峰', '0311-8896 3301', 'ONLINE', '2026-12-22 08:30:00', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_warehouse`
                  WHERE `org_id` = @org_id AND `warehouse_name` = '京石公司石家庄北库' AND `deleted` = 0);

INSERT INTO `emg_resource_warehouse`
    (`org_id`, `warehouse_name`, `warehouse_type`, `address`, `longitude`, `latitude`,
     `area`, `used_area`, `manager`, `phone`, `iot_status`, `last_sync`, `status`)
SELECT @org_id, '京石公司保定应急仓库', '抢险物资库', '保定市莲池区七一东路 126 号', 115.480000, 38.870000,
       2600.00, 1420.00, '陈晓东', '0312-8896 3302', 'ONLINE', '2026-12-22 08:35:00', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_warehouse`
                  WHERE `org_id` = @org_id AND `warehouse_name` = '京石公司保定应急仓库' AND `deleted` = 0);

INSERT INTO `emg_resource_warehouse`
    (`org_id`, `warehouse_name`, `warehouse_type`, `address`, `longitude`, `latitude`,
     `area`, `used_area`, `manager`, `phone`, `iot_status`, `last_sync`, `status`)
SELECT @org_id, '京石公司邢台备勤仓库', '综合仓库', '邢台市襄都区泉北东大街 66 号', 114.500000, 37.070000,
       1800.00, 900.00, '刘志远', '0319-8896 3303', 'OFFLINE', '2026-12-20 17:20:00', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_warehouse`
                  WHERE `org_id` = @org_id AND `warehouse_name` = '京石公司邢台备勤仓库' AND `deleted` = 0);

INSERT INTO `emg_resource_warehouse`
    (`org_id`, `warehouse_name`, `warehouse_type`, `address`, `longitude`, `latitude`,
     `area`, `used_area`, `manager`, `phone`, `iot_status`, `last_sync`, `status`)
SELECT @org_id, '京石公司涿州抢险物资库', '抢险物资库', '涿州市范阳东路 12 号', 115.970000, 39.490000,
       1500.00, 760.00, '孙强', '0312-8896 3304', 'ALARM', '2026-12-22 08:40:00', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_warehouse`
                  WHERE `org_id` = @org_id AND `warehouse_name` = '京石公司涿州抢险物资库' AND `deleted` = 0);

SET @wh_sjz := (SELECT `warehouse_id` FROM `emg_resource_warehouse`
                WHERE `org_id` = @org_id AND `warehouse_name` = '京石公司石家庄北库' AND `deleted` = 0
                ORDER BY `warehouse_id` LIMIT 1);
SET @wh_bd := (SELECT `warehouse_id` FROM `emg_resource_warehouse`
               WHERE `org_id` = @org_id AND `warehouse_name` = '京石公司保定应急仓库' AND `deleted` = 0
               ORDER BY `warehouse_id` LIMIT 1);
SET @wh_xt := (SELECT `warehouse_id` FROM `emg_resource_warehouse`
               WHERE `org_id` = @org_id AND `warehouse_name` = '京石公司邢台备勤仓库' AND `deleted` = 0
               ORDER BY `warehouse_id` LIMIT 1);
SET @wh_zz := (SELECT `warehouse_id` FROM `emg_resource_warehouse`
               WHERE `org_id` = @org_id AND `warehouse_name` = '京石公司涿州抢险物资库' AND `deleted` = 0
               ORDER BY `warehouse_id` LIMIT 1);

-- ------------------------------------------------------------------ 物资分类
SET @cat_material := (SELECT `category_id` FROM `emg_resource_category`
                      WHERE `org_id` = 0 AND `category_name` = '物资' AND `deleted` = 0 LIMIT 1);
SET @cat_heavy := (SELECT `category_id` FROM `emg_resource_category`
                   WHERE `org_id` = 0 AND `category_name` = '大型救援设备' AND `deleted` = 0 LIMIT 1);
SET @cat_device := (SELECT `category_id` FROM `emg_resource_category`
                    WHERE `org_id` = 0 AND `category_name` = '设备类' AND `deleted` = 0 LIMIT 1);
SET @cat_protect := (SELECT `category_id` FROM `emg_resource_category`
                     WHERE `org_id` = 0 AND `category_name` = '防护类' AND `deleted` = 0 LIMIT 1);
SET @cat_comm := (SELECT `category_id` FROM `emg_resource_category`
                  WHERE `org_id` = 0 AND `category_name` = '通信类' AND `deleted` = 0 LIMIT 1);
SET @cat_warn := (SELECT `category_id` FROM `emg_resource_category`
                  WHERE `org_id` = 0 AND `category_name` = '警戒类' AND `deleted` = 0 LIMIT 1);
SET @cat_life := (SELECT `category_id` FROM `emg_resource_category`
                  WHERE `org_id` = 0 AND `category_name` = '救生类' AND `deleted` = 0 LIMIT 1);

-- ------------------------------------------------------------------ 物资台账（石家庄北库）
INSERT INTO `emg_resource_material`
    (`org_id`, `category_id`, `material_name`, `spec`, `unit`, `quantity`, `warn_threshold`,
     `warehouse_id`, `location`, `owner_name`, `owner_phone`, `data_source`, `returnable`, `status`)
SELECT @org_id, @cat_material, '工业融雪剂', '50kg/袋', '袋', 60.00, 100.00,
       @wh_sjz, 'A-01', '王海峰', '0311-8896 3301', 'DEMO', 1, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_material`
                  WHERE `warehouse_id` = @wh_sjz AND `material_name` = '工业融雪剂' AND `deleted` = 0);

INSERT INTO `emg_resource_material`
    (`org_id`, `category_id`, `material_name`, `spec`, `unit`, `quantity`, `warn_threshold`,
     `warehouse_id`, `location`, `owner_name`, `owner_phone`, `data_source`, `returnable`, `status`)
SELECT @org_id, @cat_device, '重型车防滑链', '重型车用', '套', 40.00, 20.00,
       @wh_sjz, 'A-02', '王海峰', '0311-8896 3301', 'DEMO', 1, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_material`
                  WHERE `warehouse_id` = @wh_sjz AND `material_name` = '重型车防滑链' AND `deleted` = 0);

INSERT INTO `emg_resource_material`
    (`org_id`, `category_id`, `material_name`, `spec`, `unit`, `quantity`, `warn_threshold`,
     `warehouse_id`, `location`, `owner_name`, `owner_phone`, `data_source`, `returnable`, `status`)
SELECT @org_id, @cat_device, '充电式应急照明灯', 'LED 50W', '台', 35.00, 15.00,
       @wh_sjz, 'A-03', '王海峰', '0311-8896 3301', 'DEMO', 1, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_material`
                  WHERE `warehouse_id` = @wh_sjz AND `material_name` = '充电式应急照明灯' AND `deleted` = 0);

INSERT INTO `emg_resource_material`
    (`org_id`, `category_id`, `material_name`, `spec`, `unit`, `quantity`, `warn_threshold`,
     `warehouse_id`, `location`, `owner_name`, `owner_phone`, `data_source`, `returnable`, `status`)
SELECT @org_id, @cat_material, '防汛编织袋', '50kg/袋', '袋', 800.00, 500.00,
       @wh_sjz, 'B-01', '王海峰', '0311-8896 3301', 'DEMO', 0, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_material`
                  WHERE `warehouse_id` = @wh_sjz AND `material_name` = '防汛编织袋' AND `deleted` = 0);

-- ------------------------------------------------------------------ 物资台账（保定应急仓库）
INSERT INTO `emg_resource_material`
    (`org_id`, `category_id`, `material_name`, `spec`, `unit`, `quantity`, `warn_threshold`,
     `warehouse_id`, `location`, `owner_name`, `owner_phone`, `data_source`, `returnable`, `status`)
SELECT @org_id, @cat_life, '综合医用急救包', '综合型', '套', 30.00, 20.00,
       @wh_bd, 'A-01', '陈晓东', '0312-8896 3302', 'DEMO', 1, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_material`
                  WHERE `warehouse_id` = @wh_bd AND `material_name` = '综合医用急救包' AND `deleted` = 0);

INSERT INTO `emg_resource_material`
    (`org_id`, `category_id`, `material_name`, `spec`, `unit`, `quantity`, `warn_threshold`,
     `warehouse_id`, `location`, `owner_name`, `owner_phone`, `data_source`, `returnable`, `status`)
SELECT @org_id, @cat_protect, '一级化学防护服', '一级', '套', 25.00, 10.00,
       @wh_bd, 'A-02', '陈晓东', '0312-8896 3302', 'DEMO', 1, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_material`
                  WHERE `warehouse_id` = @wh_bd AND `material_name` = '一级化学防护服' AND `deleted` = 0);

INSERT INTO `emg_resource_material`
    (`org_id`, `category_id`, `material_name`, `spec`, `unit`, `quantity`, `warn_threshold`,
     `warehouse_id`, `location`, `owner_name`, `owner_phone`, `data_source`, `returnable`, `status`)
SELECT @org_id, @cat_comm, '防爆数字对讲机', '防爆', '部', 8.00, 10.00,
       @wh_bd, 'A-03', '陈晓东', '0312-8896 3302', 'DEMO', 1, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_material`
                  WHERE `warehouse_id` = @wh_bd AND `material_name` = '防爆数字对讲机' AND `deleted` = 0);

INSERT INTO `emg_resource_material`
    (`org_id`, `category_id`, `material_name`, `spec`, `unit`, `quantity`, `warn_threshold`,
     `warehouse_id`, `location`, `owner_name`, `owner_phone`, `data_source`, `returnable`, `status`)
SELECT @org_id, @cat_material, '应急饮用水', '550ml×24', '箱', 120.00, 60.00,
       @wh_bd, 'B-01', '陈晓东', '0312-8896 3302', 'DEMO', 0, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_material`
                  WHERE `warehouse_id` = @wh_bd AND `material_name` = '应急饮用水' AND `deleted` = 0);

-- ------------------------------------------------------------------ 物资台账（邢台备勤仓库）
INSERT INTO `emg_resource_material`
    (`org_id`, `category_id`, `material_name`, `spec`, `unit`, `quantity`, `warn_threshold`,
     `warehouse_id`, `location`, `owner_name`, `owner_phone`, `data_source`, `returnable`, `status`)
SELECT @org_id, @cat_warn, '反光锥桶', '70cm', '个', 150.00, 120.00,
       @wh_xt, 'A-01', '刘志远', '0319-8896 3303', 'DEMO', 1, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_material`
                  WHERE `warehouse_id` = @wh_xt AND `material_name` = '反光锥桶' AND `deleted` = 0);

INSERT INTO `emg_resource_material`
    (`org_id`, `category_id`, `material_name`, `spec`, `unit`, `quantity`, `warn_threshold`,
     `warehouse_id`, `location`, `owner_name`, `owner_phone`, `data_source`, `returnable`, `status`)
SELECT @org_id, @cat_warn, '警示带', '50m/卷', '卷', 40.00, 50.00,
       @wh_xt, 'A-02', '刘志远', '0319-8896 3303', 'DEMO', 0, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_material`
                  WHERE `warehouse_id` = @wh_xt AND `material_name` = '警示带' AND `deleted` = 0);

INSERT INTO `emg_resource_material`
    (`org_id`, `category_id`, `material_name`, `spec`, `unit`, `quantity`, `warn_threshold`,
     `warehouse_id`, `location`, `owner_name`, `owner_phone`, `data_source`, `returnable`, `status`)
SELECT @org_id, @cat_heavy, '移动抽水泵', '380V/7.5kW', '台', 4.00, 2.00,
       @wh_xt, 'A-03', '刘志远', '0319-8896 3303', 'DEMO', 1, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_material`
                  WHERE `warehouse_id` = @wh_xt AND `material_name` = '移动抽水泵' AND `deleted` = 0);

INSERT INTO `emg_resource_material`
    (`org_id`, `category_id`, `material_name`, `spec`, `unit`, `quantity`, `warn_threshold`,
     `warehouse_id`, `location`, `owner_name`, `owner_phone`, `data_source`, `returnable`, `status`)
SELECT @org_id, @cat_protect, '分体式雨衣', '加厚', '套', 60.00, 30.00,
       @wh_xt, 'B-01', '刘志远', '0319-8896 3303', 'DEMO', 1, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_material`
                  WHERE `warehouse_id` = @wh_xt AND `material_name` = '分体式雨衣' AND `deleted` = 0);

-- ------------------------------------------------------------------ 物资台账（涿州抢险物资库）
INSERT INTO `emg_resource_material`
    (`org_id`, `category_id`, `material_name`, `spec`, `unit`, `quantity`, `warn_threshold`,
     `warehouse_id`, `location`, `owner_name`, `owner_phone`, `data_source`, `returnable`, `status`)
SELECT @org_id, @cat_material, '环保融雪剂', '25kg/袋', '袋', 45.00, 80.00,
       @wh_zz, 'A-01', '孙强', '0312-8896 3304', 'DEMO', 1, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_material`
                  WHERE `warehouse_id` = @wh_zz AND `material_name` = '环保融雪剂' AND `deleted` = 0);

INSERT INTO `emg_resource_material`
    (`org_id`, `category_id`, `material_name`, `spec`, `unit`, `quantity`, `warn_threshold`,
     `warehouse_id`, `location`, `owner_name`, `owner_phone`, `data_source`, `returnable`, `status`)
SELECT @org_id, @cat_life, '应急救援帐篷', '12㎡', '顶', 12.00, 6.00,
       @wh_zz, 'A-02', '孙强', '0312-8896 3304', 'DEMO', 1, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_material`
                  WHERE `warehouse_id` = @wh_zz AND `material_name` = '应急救援帐篷' AND `deleted` = 0);

INSERT INTO `emg_resource_material`
    (`org_id`, `category_id`, `material_name`, `spec`, `unit`, `quantity`, `warn_threshold`,
     `warehouse_id`, `location`, `owner_name`, `owner_phone`, `data_source`, `returnable`, `status`)
SELECT @org_id, @cat_heavy, '移动发电机', '20kW', '台', 3.00, 2.00,
       @wh_zz, 'A-03', '孙强', '0312-8896 3304', 'DEMO', 1, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_material`
                  WHERE `warehouse_id` = @wh_zz AND `material_name` = '移动发电机' AND `deleted` = 0);

INSERT INTO `emg_resource_material`
    (`org_id`, `category_id`, `material_name`, `spec`, `unit`, `quantity`, `warn_threshold`,
     `warehouse_id`, `location`, `owner_name`, `owner_phone`, `data_source`, `returnable`, `status`)
SELECT @org_id, @cat_comm, '卫星电话', '天通一号', '部', 6.00, 4.00,
       @wh_zz, 'B-01', '孙强', '0312-8896 3304', 'DEMO', 1, 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_material`
                  WHERE `warehouse_id` = @wh_zz AND `material_name` = '卫星电话' AND `deleted` = 0);

-- ------------------------------------------------------------------ 应急机构
INSERT INTO `emg_resource_emergency_org`
    (`org_id`, `warehouse_id`, `org_name`, `org_type`, `address`, `phone`, `leader`, `leader_title`,
     `duties`, `coverage`, `event_types`, `staff_count`, `audit_status`, `data_source`)
SELECT @org_id, @wh_sjz, '京石公司石家庄养护中心', '养护单位', '石家庄市长安区胜利北街 88 号',
       '0311-8896 3301', '王海峰', '主任', '负责石家庄段路基路面与桥隧养护、冬季除雪保通',
       '京港澳高速石家庄段', '交通事故,冰雪灾害,水毁灾害', 18, 'APPROVED', 'DEMO'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_emergency_org`
                  WHERE `org_id` = @org_id AND `org_name` = '京石公司石家庄养护中心' AND `deleted` = 0);

INSERT INTO `emg_resource_emergency_org`
    (`org_id`, `warehouse_id`, `org_name`, `org_type`, `address`, `phone`, `leader`, `leader_title`,
     `duties`, `coverage`, `event_types`, `staff_count`, `audit_status`, `data_source`)
SELECT @org_id, @wh_bd, '京石公司保定路政大队', '养护单位', '保定市莲池区七一东路 126 号',
       '0312-8896 3302', '陈晓东', '大队长', '负责保定段路政巡查、清障救援与现场警戒',
       '京港澳高速保定段', '交通事故,恶劣天气', 14, 'APPROVED', 'DEMO'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_emergency_org`
                  WHERE `org_id` = @org_id AND `org_name` = '京石公司保定路政大队' AND `deleted` = 0);

SET @emg_org_sjz := (SELECT `emergency_org_id` FROM `emg_resource_emergency_org`
                     WHERE `org_id` = @org_id AND `org_name` = '京石公司石家庄养护中心' AND `deleted` = 0
                     ORDER BY `emergency_org_id` LIMIT 1);
SET @emg_org_bd := (SELECT `emergency_org_id` FROM `emg_resource_emergency_org`
                    WHERE `org_id` = @org_id AND `org_name` = '京石公司保定路政大队' AND `deleted` = 0
                    ORDER BY `emergency_org_id` LIMIT 1);

-- ------------------------------------------------------------------ 救援队伍
INSERT INTO `emg_resource_rescue_team`
    (`org_id`, `warehouse_id`, `team_name`, `team_type`, `people_count`, `leader`, `phone`, `location`,
     `event_types`, `equipment`, `expert_names`, `team_status`, `audit_status`, `emergency_org_id`)
SELECT @org_id, @wh_sjz, '京石公司石家庄抢险队', '综合救援', 22, '王海峰', '0311-8896 3301',
       '石家庄北库', '交通事故,冰雪灾害', '除雪车、破拆工具、发电机组', '王海峰',
       'ON_DUTY', 'APPROVED', @emg_org_sjz
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_rescue_team`
                  WHERE `org_id` = @org_id AND `team_name` = '京石公司石家庄抢险队' AND `deleted` = 0);

INSERT INTO `emg_resource_rescue_team`
    (`org_id`, `warehouse_id`, `team_name`, `team_type`, `people_count`, `leader`, `phone`, `location`,
     `event_types`, `equipment`, `expert_names`, `team_status`, `audit_status`, `emergency_org_id`)
SELECT @org_id, @wh_bd, '京石公司保定清障队', '养护抢险', 16, '陈晓东', '0312-8896 3302',
       '保定应急仓库', '交通事故,恶劣天气', '清障车、拖车、警示设施', '陈晓东',
       'ON_DUTY', 'APPROVED', @emg_org_bd
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_rescue_team`
                  WHERE `org_id` = @org_id AND `team_name` = '京石公司保定清障队' AND `deleted` = 0);

-- ------------------------------------------------------------------ 运输车辆
SET @company_id := (SELECT `company_id` FROM `emg_resource_transport_company`
                    WHERE `org_id` = @org_id AND `deleted` = 0 ORDER BY `company_id` LIMIT 1);

INSERT INTO `emg_resource_transport_vehicle`
    (`org_id`, `warehouse_id`, `plate`, `vehicle_type`, `capacity`, `company_id`, `driver`,
     `vehicle_status`, `audit_status`, `location`, `mileage`, `insurance_expire`, `inspection_expire`)
SELECT @org_id, @wh_zz, '冀A·E4211', '除雪车', '12 吨', @company_id, '张伟',
       'AVAILABLE', 'APPROVED', '涿州抢险物资库', 32000.00, '2027-03-15', '2027-01-20'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_transport_vehicle`
                  WHERE `org_id` = @org_id AND `plate` = '冀A·E4211' AND `deleted` = 0);

INSERT INTO `emg_resource_transport_vehicle`
    (`org_id`, `warehouse_id`, `plate`, `vehicle_type`, `capacity`, `company_id`, `driver`,
     `vehicle_status`, `audit_status`, `location`, `mileage`, `insurance_expire`, `inspection_expire`)
SELECT @org_id, @wh_bd, '冀F·E4335', '平板拖车', '30 吨', @company_id, '赵磊',
       'AVAILABLE', 'APPROVED', '保定应急仓库', 56000.00, '2027-05-10', '2027-02-18'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_transport_vehicle`
                  WHERE `org_id` = @org_id AND `plate` = '冀F·E4335' AND `deleted` = 0);

INSERT INTO `emg_resource_transport_vehicle`
    (`org_id`, `warehouse_id`, `plate`, `vehicle_type`, `capacity`, `company_id`, `driver`,
     `vehicle_status`, `audit_status`, `location`, `mileage`, `insurance_expire`, `inspection_expire`)
SELECT @org_id, @wh_xt, '冀A·E4456', '应急发电车', '200kW', @company_id, '孙强',
       'AVAILABLE', 'APPROVED', '邢台备勤仓库', 21000.00, '2027-04-08', '2027-03-02'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_transport_vehicle`
                  WHERE `org_id` = @org_id AND `plate` = '冀A·E4456' AND `deleted` = 0);

-- ------------------------------------------------------------------ 应急专家
INSERT INTO `emg_resource_expert`
    (`org_id`, `warehouse_id`, `expert_name`, `unit`, `birth_month`, `gender`, `title`, `post`,
     `phone`, `address`, `field`, `specialties`, `audit_status`, `data_source`)
SELECT @org_id, @wh_sjz, '王海峰', '河北交投集团京石公司', '1978-06', '男', '高级工程师', '养护中心主任',
       '13803110011', '石家庄市长安区', '道路养护', '路基路面病害处置、冬季除雪保通', 'APPROVED', 'DEMO'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_expert`
                  WHERE `org_id` = @org_id AND `expert_name` = '王海峰' AND `deleted` = 0);

INSERT INTO `emg_resource_expert`
    (`org_id`, `warehouse_id`, `expert_name`, `unit`, `birth_month`, `gender`, `title`, `post`,
     `phone`, `address`, `field`, `specialties`, `audit_status`, `data_source`)
SELECT @org_id, @wh_bd, '陈晓东', '保定市应急管理局', '1980-11', '男', '高级工程师', '应急协调科科长',
       '13903120022', '保定市莲池区', '应急管理', '跨部门应急联动、清障救援组织', 'APPROVED', 'DEMO'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_expert`
                  WHERE `org_id` = @org_id AND `expert_name` = '陈晓东' AND `deleted` = 0);

INSERT INTO `emg_resource_expert`
    (`org_id`, `warehouse_id`, `expert_name`, `unit`, `birth_month`, `gender`, `title`, `post`,
     `phone`, `address`, `field`, `specialties`, `audit_status`, `data_source`)
SELECT @org_id, @wh_xt, '刘志远', '邢台市交通运输局', '1975-03', '男', '教授级高级工程师', '总工程师',
       '13703190033', '邢台市襄都区', '桥梁隧道', '桥梁结构检测与抢修加固', 'APPROVED', 'DEMO'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `emg_resource_expert`
                  WHERE `org_id` = @org_id AND `expert_name` = '刘志远' AND `deleted` = 0);

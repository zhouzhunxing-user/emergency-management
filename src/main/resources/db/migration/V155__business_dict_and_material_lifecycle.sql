-- 业务枚举数据字典化与物资生命周期可选增强：
-- 1) 预置 10 类业务数据字典（幂等写入，dict_value 与业务库存储值保持一致）；
-- 2) 应急物资增加效期、临期提醒、存储环境要求、本级自留数量等可空字段；
-- 3) 补齐演示数据（仅空值回填，不影响未填写的存量物资）。

-- 1. 业务数据字典
INSERT IGNORE INTO `sys_dict_type` (`dict_type`, `dict_name`, `status`) VALUES
('emg_event_type', '应急事件类别', 1),
('emg_rescue_post', '应急救援岗位', 1),
('emg_team_tech_level', '救援队伍技术水平', 1),
('emg_driver_license_type', '驾驶员准驾车型', 1),
('emg_driver_skill_type', '驾驶员技能分类', 1),
('emg_transport_vehicle_type', '应急运输车辆类型', 1),
('emg_material_unit', '物资常用计量单位', 1),
('emg_warehouse_type', '应急仓库类型', 1),
('emg_transfer_logistics', '物资调拨运输方式', 1),
('emg_storage_env', '存储环境类型', 1);

INSERT IGNORE INTO `sys_dict_data` (`dict_type`, `dict_label`, `dict_value`, `sort_order`, `status`) VALUES
('emg_event_type', '交通事故', '交通事故', 1, 1),
('emg_event_type', '恶劣天气', '恶劣天气', 2, 1),
('emg_event_type', '道路抢通', '道路抢通', 3, 1),
('emg_event_type', '危险货物运输', '危险货物运输', 4, 1),
('emg_event_type', '设施抢修', '设施抢修', 5, 1),
('emg_event_type', '人员受伤', '人员受伤', 6, 1),
('emg_event_type', '其他', '其他', 7, 1),

('emg_rescue_post', '现场指挥员', '现场指挥员', 1, 1),
('emg_rescue_post', '抢险队员', '抢险队员', 2, 1),
('emg_rescue_post', '通信保障员', '通信保障员', 3, 1),
('emg_rescue_post', '急救医生', '急救医生', 4, 1),
('emg_rescue_post', '驾驶员', '驾驶员', 5, 1),
('emg_rescue_post', '后台调度员', '后台调度员', 6, 1),
('emg_rescue_post', '技术专家', '技术专家', 7, 1),
('emg_rescue_post', '清障操作员', '清障操作员', 8, 1),

('emg_team_tech_level', '一级', '一级', 1, 1),
('emg_team_tech_level', '二级', '二级', 2, 1),
('emg_team_tech_level', '三级', '三级', 3, 1),
('emg_team_tech_level', '专业级', '专业级', 4, 1),

('emg_driver_license_type', 'A1', 'A1', 1, 1),
('emg_driver_license_type', 'A2', 'A2', 2, 1),
('emg_driver_license_type', 'A3', 'A3', 3, 1),
('emg_driver_license_type', 'B1', 'B1', 4, 1),
('emg_driver_license_type', 'B2', 'B2', 5, 1),
('emg_driver_license_type', 'C1', 'C1', 6, 1),
('emg_driver_license_type', 'C2', 'C2', 7, 1),

('emg_driver_skill_type', '客运疏散', '客运疏散', 1, 1),
('emg_driver_skill_type', '应急物资货运', '应急物资货运', 2, 1),
('emg_driver_skill_type', '危化品运输', '危化品运输', 3, 1),
('emg_driver_skill_type', '大件平板托运', '大件平板托运', 4, 1),
('emg_driver_skill_type', '恶劣天气及山区驾驶', '恶劣天气及山区驾驶', 5, 1),

('emg_transport_vehicle_type', '大型应急客车', '大型应急客车', 1, 1),
('emg_transport_vehicle_type', '固定班线旅游客车', '固定班线旅游客车', 2, 1),
('emg_transport_vehicle_type', '厢式物资运输车', '厢式物资运输车', 3, 1),
('emg_transport_vehicle_type', '重型平板运输车', '重型平板运输车', 4, 1),
('emg_transport_vehicle_type', '高栏物资运输车', '高栏物资运输车', 5, 1),
('emg_transport_vehicle_type', '冷链应急车', '冷链应急车', 6, 1),

('emg_material_unit', '袋', '袋', 1, 1),
('emg_material_unit', '箱', '箱', 2, 1),
('emg_material_unit', '台', '台', 3, 1),
('emg_material_unit', '套', '套', 4, 1),
('emg_material_unit', '个', '个', 5, 1),
('emg_material_unit', '部', '部', 6, 1),
('emg_material_unit', '根', '根', 7, 1),
('emg_material_unit', '副', '副', 8, 1),
('emg_material_unit', '卷', '卷', 9, 1),
('emg_material_unit', '吨', '吨', 10, 1),
('emg_material_unit', '件', '件', 11, 1),

('emg_warehouse_type', '综合仓库', '综合仓库', 1, 1),
('emg_warehouse_type', '物资储备库', '物资储备库', 2, 1),
('emg_warehouse_type', '设备库', '设备库', 3, 1),
('emg_warehouse_type', '危化品库', '危化品库', 4, 1),
('emg_warehouse_type', '前置保障点', '前置保障点', 5, 1),

('emg_transfer_logistics', '自有车辆', '自有车辆', 1, 1),
('emg_transfer_logistics', '应急运力调度', '应急运力调度', 2, 1),
('emg_transfer_logistics', '外部物流', '外部物流', 3, 1),
('emg_transfer_logistics', '快递专车', '快递专车', 4, 1),

('emg_storage_env', '常温', '常温', 1, 1),
('emg_storage_env', '阴凉干燥', '阴凉干燥', 2, 1),
('emg_storage_env', '冷藏', '冷藏', 3, 1),
('emg_storage_env', '防潮防爆', '防潮防爆', 4, 1);

-- 2. 物资生命周期可选字段（全部可空：不填不校验不干扰）
ALTER TABLE `emg_resource_material`
    ADD COLUMN `production_date` DATE NULL COMMENT '生产日期' AFTER `batch_no`,
    ADD COLUMN `expire_date` DATE NULL COMMENT '有效期至' AFTER `production_date`,
    ADD COLUMN `expire_warn_days` INT NULL COMMENT '临期提前提醒天数（空默认30天）' AFTER `expire_date`,
    ADD COLUMN `storage_requirement` VARCHAR(40) NULL COMMENT '存储环境要求（字典 emg_storage_env）' AFTER `expire_warn_days`,
    ADD COLUMN `self_reserve_qty` DECIMAL(12,2) NULL COMMENT '本级自留保底数量（对外调拨时刨除）' AFTER `storage_requirement`,
    ADD INDEX `idx_resource_material_expire` (`org_id`, `expire_date`);

-- 3. 演示数据补齐（仅空值回填）
UPDATE `emg_resource_transport_driver`
SET `skill_type` = '客运疏散,恶劣天气及山区驾驶'
WHERE `driver_id` = 1 AND (`skill_type` IS NULL OR `skill_type` = '');

UPDATE `emg_resource_transport_driver`
SET `skill_type` = '应急物资货运'
WHERE `driver_id` = 2 AND (`skill_type` IS NULL OR `skill_type` = '');

UPDATE `emg_resource_transport_driver`
SET `skill_type` = '客运疏散'
WHERE `driver_id` = 3 AND (`skill_type` IS NULL OR `skill_type` = '');

UPDATE `emg_resource_transport_driver`
SET `skill_type` = '大件平板托运,应急物资货运'
WHERE `driver_id` = 4 AND (`skill_type` IS NULL OR `skill_type` = '');

UPDATE `emg_resource_transport_driver`
SET `skill_type` = '客运疏散,应急物资货运'
WHERE `driver_id` = 5 AND (`skill_type` IS NULL OR `skill_type` = '');

UPDATE `emg_resource_transport_driver`
SET `skill_type` = '应急物资货运'
WHERE `driver_id` = 6 AND (`skill_type` IS NULL OR `skill_type` = '');

-- material_id = 12（京石公司 医用急救包）：演示临期提醒、仓库环境不匹配提示与自留数量
UPDATE `emg_resource_material`
SET `production_date` = COALESCE(`production_date`, '2025-01-10'),
    `expire_date` = COALESCE(`expire_date`, '2027-01-05'),
    `expire_warn_days` = COALESCE(`expire_warn_days`, 30),
    `storage_requirement` = COALESCE(`storage_requirement`, '阴凉干燥'),
    `self_reserve_qty` = COALESCE(`self_reserve_qty`, 15.00)
WHERE `material_id` = 12;

-- material_id = 10（京石公司 环保融雪剂）
UPDATE `emg_resource_material`
SET `production_date` = COALESCE(`production_date`, '2026-06-01'),
    `expire_date` = COALESCE(`expire_date`, '2028-06-01'),
    `storage_requirement` = COALESCE(`storage_requirement`, '常温'),
    `self_reserve_qty` = COALESCE(`self_reserve_qty`, 30.00)
WHERE `material_id` = 10;

-- material_id = 1（省路网中心 环保融雪剂）
UPDATE `emg_resource_material`
SET `production_date` = COALESCE(`production_date`, '2026-05-01'),
    `expire_date` = COALESCE(`expire_date`, '2028-05-01'),
    `storage_requirement` = COALESCE(`storage_requirement`, '常温'),
    `self_reserve_qty` = COALESCE(`self_reserve_qty`, 80.00)
WHERE `material_id` = 1;

-- 应急预案模块整体规则收口与菜单架构统一（V174）：
-- 1) 预案模块 6 套业务字典全面收口（org_id = 0，幂等）
-- 2) 模板彻底机构隔离 + 各机构独立预置 4 类标准模板（幂等）
-- 3) 拆分「演练与培训」为「应急预案」下独立菜单并调整预案模块菜单排序（幂等）

-- ============================================================
-- 1. 预案模块 6 套业务字典收口（org_id = 0）
-- ============================================================

-- 1.1 事件类别字典 emg_event_type：
-- 冗余旧词保留物理行（避免影响资源台账等历史文本），仅通过 status 置为停用
UPDATE `sys_dict_data`
SET `status` = 0
WHERE `org_id` = 0 AND `dict_type` = 'emg_event_type'
  AND `dict_value` IN ('道路抢通', '设施抢修', '人员受伤', '综合');

-- 15 个清晰不重叠项统一启用并按业务顺序排序，4 类预置模板对应事件类别排在最前 4 位
INSERT INTO `sys_dict_data` (`org_id`, `dict_type`, `dict_label`, `dict_value`, `sort_order`, `status`)
SELECT 0, 'emg_event_type', t.label, t.label, t.sort_order, 1
FROM (
    SELECT '恶劣天气' AS label, 1 AS sort_order
    UNION ALL SELECT '交通事故', 2
    UNION ALL SELECT '施工养护', 3
    UNION ALL SELECT '大型活动', 4
    UNION ALL SELECT '水毁灾害', 5
    UNION ALL SELECT '危险货物运输', 6
    UNION ALL SELECT '隧道事故', 7
    UNION ALL SELECT '桥梁事故', 8
    UNION ALL SELECT '重点物资运输', 9
    UNION ALL SELECT '枢纽人员疏散', 10
    UNION ALL SELECT '公共卫生事件', 11
    UNION ALL SELECT '社会安全事件', 12
    UNION ALL SELECT '交通拥堵', 13
    UNION ALL SELECT '设施故障', 14
    UNION ALL SELECT '其他', 99
) t
ON DUPLICATE KEY UPDATE
    `dict_label` = VALUES(`dict_label`),
    `sort_order` = VALUES(`sort_order`),
    `status` = 1,
    `deleted` = 0;

-- 1.2 新增 5 套业务字典类型（org_id = 0，幂等）
INSERT INTO `sys_dict_type` (`dict_type`, `dict_name`, `status`)
SELECT t.dict_type, t.dict_name, 1
FROM (
    SELECT 'emg_plan_category' AS dict_type, '预案类型' AS dict_name
    UNION ALL SELECT 'emg_event_level', '事件与响应级别'
    UNION ALL SELECT 'emg_impact_degree', '事件影响程度'
    UNION ALL SELECT 'emg_impact_scope', '事件影响范围'
    UNION ALL SELECT 'emg_road_direction', '行车方向'
) t
ON DUPLICATE KEY UPDATE
    `dict_name` = VALUES(`dict_name`),
    `status` = 1,
    `deleted` = 0;

INSERT INTO `sys_dict_data` (`org_id`, `dict_type`, `dict_label`, `dict_value`, `sort_order`, `status`)
SELECT 0, t.dict_type, t.dict_label, t.dict_value, t.sort_order, 1
FROM (
    SELECT 'emg_plan_category' AS dict_type, '总体预案' AS dict_label, '总体预案' AS dict_value, 1 AS sort_order
    UNION ALL SELECT 'emg_plan_category', '专项预案', '专项预案', 2
    UNION ALL SELECT 'emg_plan_category', '现场处置方案', '现场处置方案', 3
    UNION ALL SELECT 'emg_event_level', 'Ⅰ级', 'Ⅰ级', 1
    UNION ALL SELECT 'emg_event_level', 'Ⅱ级', 'Ⅱ级', 2
    UNION ALL SELECT 'emg_event_level', 'Ⅲ级', 'Ⅲ级', 3
    UNION ALL SELECT 'emg_event_level', 'Ⅳ级', 'Ⅳ级', 4
    UNION ALL SELECT 'emg_impact_degree', '严重', '严重', 1
    UNION ALL SELECT 'emg_impact_degree', '较严重', '较严重', 2
    UNION ALL SELECT 'emg_impact_degree', '一般', '一般', 3
    UNION ALL SELECT 'emg_impact_scope', '全网级', '全网级', 1
    UNION ALL SELECT 'emg_impact_scope', '区域级', '区域级', 2
    UNION ALL SELECT 'emg_impact_scope', '路段级', '路段级', 3
    UNION ALL SELECT 'emg_impact_scope', '点位级', '点位级', 4
    UNION ALL SELECT 'emg_road_direction', '双向', '双向', 1
    UNION ALL SELECT 'emg_road_direction', '上行', '上行', 2
    UNION ALL SELECT 'emg_road_direction', '下行', '下行', 3
    UNION ALL SELECT 'emg_road_direction', '单向', '单向', 4
) t
ON DUPLICATE KEY UPDATE
    `dict_label` = VALUES(`dict_label`),
    `sort_order` = VALUES(`sort_order`),
    `status` = 1,
    `deleted` = 0;

-- ============================================================
-- 2. 模板彻底机构隔离 + 各机构独立预置 4 类标准模板
-- ============================================================

-- 2.1 彻底取消跨机构共享模板：所有存量模板共享范围统一收口为本级 LOCAL
UPDATE `emg_plan_template`
SET `share_scope` = 'LOCAL'
WHERE `share_scope` IS NULL OR `share_scope` <> 'LOCAL';

-- 2.2 修正省级 4 套标准模板：影响程度统一、地域与环境参数留空（通用标准模板）
UPDATE `emg_plan_template`
SET `impacts` = '严重,较严重,一般',
    `roads` = NULL,
    `direction` = NULL,
    `region` = NULL
WHERE `org_id` = 1
  AND `template_code` IN ('MB-PROV-STD-01', 'MB-PROV-STD-02', 'MB-PROV-STD-03', 'MB-PROV-STD-04')
  AND `deleted` = 0;

-- 2.3 为所有现存有效机构（非省级）幂等插入各自机构独立的 4 套标准模板
--     template_code = MB-STD-{org_id}-01 ~ 04，完整复用 V173 修正后的 5 个标准 POJO JSON 字段
INSERT INTO `emg_plan_template`
(`org_id`, `template_code`, `template_name`, `category`, `event_type`, `levels`, `impacts`, `impact_scope`,
 `roads`, `direction`, `region`, `env_factors`, `keywords`, `version`, `status`, `share_scope`, `data_source`,
 `effective_date`, `usage_count`, `owner_name`, `description`,
 `nodes_json`, `tasks_json`, `resources_json`, `staff_json`, `variables_json`, `deleted`)
SELECT o.`org_id`,
       CONCAT('MB-STD-', o.`org_id`, '-', s.seq),
       CONCAT(o.`org_name`, s.name_suffix),
       t.`category`, t.`event_type`, t.`levels`, '严重,较严重,一般', t.`impact_scope`,
       NULL, NULL, NULL, t.`env_factors`, t.`keywords`, t.`version`, 'PUBLISHED', 'LOCAL', 'SYSTEM',
       CURDATE(), 0, t.`owner_name`, t.`description`,
       t.`nodes_json`, t.`tasks_json`, t.`resources_json`, t.`staff_json`, t.`variables_json`, 0
FROM `sys_org` o
JOIN (
    SELECT '01' AS seq, 'MB-PROV-STD-01' AS src_code, '恶劣天气应急预案标准模板' AS name_suffix
    UNION ALL SELECT '02', 'MB-PROV-STD-02', '交通事故应急预案标准模板'
    UNION ALL SELECT '03', 'MB-PROV-STD-03', '施工养护应急预案标准模板'
    UNION ALL SELECT '04', 'MB-PROV-STD-04', '大型活动应急预案标准模板'
) s
JOIN `emg_plan_template` t
  ON t.`org_id` = 1 AND t.`template_code` = s.src_code AND t.`deleted` = 0
WHERE o.`deleted` = 0
  AND o.`status` = 1
  AND o.`org_id` <> 1
  AND NOT EXISTS (
      SELECT 1 FROM `emg_plan_template` x
      WHERE x.`org_id` = o.`org_id`
        AND x.`template_code` = CONCAT('MB-STD-', o.`org_id`, '-', s.seq)
        AND x.`deleted` = 0
  );

-- ============================================================
-- 3. 拆分「演练与培训」为「应急预案」下独立菜单（幂等）
-- ============================================================

-- 3.1 新增菜单 7425：演练与培训（M，/plan/drills，plan/PlanDrillView，plan:drill:list）
INSERT INTO `sys_menu`
(`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`)
SELECT 7425, 30, 3, '演练与培训', 'M', '/plan/drills', 'plan/PlanDrillView', 'plan:drill:list', 'VideoPlay', 1, 1
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `menu_id` = 7425 OR `perms` = 'plan:drill:list');

-- 3.2 调整「应急预案(30)」下菜单排序；7420 预案编制保持隐藏
UPDATE `sys_menu` SET `sort_order` = 1 WHERE `menu_id` = 7400;
UPDATE `sys_menu` SET `sort_order` = 2 WHERE `menu_id` = 7410;
UPDATE `sys_menu` SET `sort_order` = 3 WHERE `menu_id` = 7425;
UPDATE `sys_menu` SET `sort_order` = 4 WHERE `menu_id` = 7430;
UPDATE `sys_menu` SET `sort_order` = 5 WHERE `menu_id` = 7440;
UPDATE `sys_menu` SET `visible` = 0 WHERE `menu_id` = 7420;

-- 3.3 维护演练计划按钮 7443（plan:drill:edit）从预案库(7400)迁移至演练与培训(7425)下
UPDATE `sys_menu`
SET `parent_id` = 7425, `sort_order` = 1
WHERE `menu_id` = 7443;

-- 3.4 向所有未删除启用的 SYS_ADMIN、BUSINESS_ADMIN、DUTY_LEADER、DUTY_OPERATOR 角色幂等授予 7425
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
JOIN `sys_menu` m ON m.`menu_id` = 7425
WHERE r.`deleted` = 0 AND r.`status` = 1
  AND r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER', 'DUTY_OPERATOR');

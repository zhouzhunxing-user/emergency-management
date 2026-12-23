-- 6.2.3.8 与 6.2.3.6 预案模板治理与标准化：
-- 1) 模板使用申请表（敏感字段加密+脱敏，接入统一审批引擎，本级审批）
-- 2) 模板可配置校验规则表（org_id=0 平台默认 + 本机构覆盖）
-- 3) 模板备份快照表（手动备份与发布自动备份）
-- 4) 菜单按钮权限、审批流与通知模板预置
-- 5) 事件类别数据字典补齐与省级四大类标准共享模板预置

-- 1. 模板使用申请表
CREATE TABLE IF NOT EXISTS `emg_plan_template_apply` (
    `apply_id`              bigint        NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`                bigint        NOT NULL COMMENT '申请所属机构ID(本级审批)',
    `apply_no`              varchar(40)   NOT NULL COMMENT '申请单号',
    `template_id`           bigint        NOT NULL COMMENT '申请使用的模板ID',
    `template_code`         varchar(64)   DEFAULT NULL COMMENT '模板编号快照',
    `template_name`         varchar(200)  NOT NULL COMMENT '模板名称快照',
    `applicant_id`          bigint        NOT NULL COMMENT '申请人ID',
    `applicant_name`        varchar(64)   NOT NULL COMMENT '申请人姓名',
    `applicant_unit_cipher` varchar(512)  NOT NULL COMMENT '申请单位密文(AES-GCM)',
    `applicant_unit_mask`   varchar(120)  NOT NULL COMMENT '申请单位脱敏展示',
    `usage_scene_cipher`    varchar(1024) NOT NULL COMMENT '使用场景密文(AES-GCM)',
    `usage_scene_mask`      varchar(200)  NOT NULL COMMENT '使用场景脱敏展示',
    `valid_until`           date          NOT NULL COMMENT '申请有效期至',
    `status`                varchar(20)   NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING待审批/APPROVED已通过/REJECTED已退回/WITHDRAWN已撤回',
    `approver`              varchar(64)   DEFAULT NULL COMMENT '审批人',
    `approve_time`          datetime      DEFAULT NULL COMMENT '审批时间',
    `approve_remark`        varchar(500)  DEFAULT NULL COMMENT '审批意见',
    `create_by`             bigint        DEFAULT NULL COMMENT '创建者',
    `create_time`           datetime      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`             bigint        DEFAULT NULL COMMENT '更新者',
    `update_time`           datetime      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`               int           NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`apply_id`) USING BTREE,
    KEY `idx_tpl_apply_org_status` (`org_id`, `status`),
    KEY `idx_tpl_apply_tpl` (`template_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急预案模板使用申请表';

-- 2. 模板内容校验规则表
CREATE TABLE IF NOT EXISTS `emg_plan_template_rule` (
    `rule_id`       bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`        bigint       NOT NULL DEFAULT 0 COMMENT '0=平台默认规则，非0=本机构规则',
    `rule_code`     varchar(50)  NOT NULL COMMENT '规则编码',
    `rule_name`     varchar(120) NOT NULL COMMENT '规则名称',
    `rule_type`     varchar(40)  NOT NULL COMMENT 'MIN_NODES/REQUIRE_TASKS/REQUIRE_RESOURCES/REQUIRE_STAFF/REQUIRE_SCOPE/REQUIRE_KEYWORDS',
    `threshold_val` int          NOT NULL DEFAULT 1 COMMENT '阈值(如最少节点数)',
    `severity`      varchar(20)  NOT NULL DEFAULT 'BLOCK' COMMENT 'BLOCK阻断发布/WARN告警提示',
    `enabled`       tinyint      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
    `description`   varchar(300) DEFAULT NULL COMMENT '规则说明',
    `create_by`     bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`   datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`     bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`   datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`       int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`rule_id`) USING BTREE,
    KEY `idx_tpl_rule_org_code` (`org_id`, `rule_code`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急预案模板内容校验规则表';

INSERT INTO `emg_plan_template_rule`
(`org_id`, `rule_code`, `rule_name`, `rule_type`, `threshold_val`, `severity`, `enabled`, `description`, `deleted`)
SELECT 0, 'TPL_MIN_NODES', '处置流程节点不少于1个', 'MIN_NODES', 1, 'BLOCK', 1, '模板发布前至少包含指定数量的处置流程节点', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_plan_template_rule` WHERE `org_id` = 0 AND `rule_code` = 'TPL_MIN_NODES' AND `deleted` = 0);

INSERT INTO `emg_plan_template_rule`
(`org_id`, `rule_code`, `rule_name`, `rule_type`, `threshold_val`, `severity`, `enabled`, `description`, `deleted`)
SELECT 0, 'TPL_REQUIRE_SCOPE', '适用级别与影响范围必填', 'REQUIRE_SCOPE', 1, 'BLOCK', 1, '模板发布前需明确适用事件级别与影响范围', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_plan_template_rule` WHERE `org_id` = 0 AND `rule_code` = 'TPL_REQUIRE_SCOPE' AND `deleted` = 0);

INSERT INTO `emg_plan_template_rule`
(`org_id`, `rule_code`, `rule_name`, `rule_type`, `threshold_val`, `severity`, `enabled`, `description`, `deleted`)
SELECT 0, 'TPL_REQUIRE_TASKS', '建议配置处置任务规则', 'REQUIRE_TASKS', 1, 'WARN', 1, '建议补充标准化处置任务规则，便于事件一键派生任务', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_plan_template_rule` WHERE `org_id` = 0 AND `rule_code` = 'TPL_REQUIRE_TASKS' AND `deleted` = 0);

INSERT INTO `emg_plan_template_rule`
(`org_id`, `rule_code`, `rule_name`, `rule_type`, `threshold_val`, `severity`, `enabled`, `description`, `deleted`)
SELECT 0, 'TPL_REQUIRE_RES_STAFF', '建议配置联动资源或人员规则', 'REQUIRE_RESOURCES', 1, 'WARN', 1, '建议配置联动物资或人员编组规则，提升应急响应完整度', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_plan_template_rule` WHERE `org_id` = 0 AND `rule_code` = 'TPL_REQUIRE_RES_STAFF' AND `deleted` = 0);

-- 3. 模板备份快照表
CREATE TABLE IF NOT EXISTS `emg_plan_template_backup` (
    `backup_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`        bigint       NOT NULL COMMENT '机构ID',
    `template_id`   bigint       NOT NULL COMMENT '模板ID',
    `template_code` varchar(64)  DEFAULT NULL COMMENT '模板编号',
    `template_name` varchar(200) NOT NULL COMMENT '模板名称',
    `version`       varchar(32)  DEFAULT NULL COMMENT '版本号',
    `backup_type`   varchar(20)  NOT NULL DEFAULT 'MANUAL' COMMENT 'MANUAL手动/AUTO_PUBLISH发布自动备份',
    `snapshot_json` mediumtext   NOT NULL COMMENT '模板完整快照JSON',
    `file_size`     bigint       NOT NULL DEFAULT 0 COMMENT '快照字节数',
    `operator_name` varchar(64)  DEFAULT NULL COMMENT '操作人',
    `backup_status` varchar(20)  NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL正常',
    `create_by`     bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`   datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`     bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`   datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`       int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`backup_id`) USING BTREE,
    KEY `idx_tpl_backup_org_tpl` (`org_id`, `template_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急预案模板备份快照表';

-- 4. 菜单、按钮权限与默认审批流（幂等）
INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
SELECT 7417, 7410, 7, '审核模板申请', 'F', 'plan:template:approve', 1, 1
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `menu_id` = 7417 OR `perms` = 'plan:template:approve');

INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
SELECT 7418, 7410, 8, '申请使用模板', 'F', 'plan:template:apply', 1, 1
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `menu_id` = 7418 OR `perms` = 'plan:template:apply');

INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
SELECT 7419, 7410, 9, '维护校验规则与备份', 'F', 'plan:template:govern', 1, 1
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `menu_id` = 7419 OR `perms` = 'plan:template:govern');

INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
JOIN `sys_menu` m ON m.`menu_id` IN (7417, 7418, 7419)
WHERE r.`deleted` = 0 AND r.`status` = 1
  AND r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN');

INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
JOIN `sys_menu` m ON m.`menu_id` IN (7417, 7418)
WHERE r.`deleted` = 0 AND r.`status` = 1
  AND r.`role_code` = 'DUTY_LEADER';

INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
JOIN `sys_menu` m ON m.`menu_id` = 7418
WHERE r.`deleted` = 0 AND r.`status` = 1
  AND r.`role_code` = 'DUTY_OPERATOR';

-- 默认审批流程：预案模板使用申请审批（org_id = 0）
INSERT IGNORE INTO `emg_approval_flow_def`
(`org_id`, `biz_type`, `flow_name`, `module_name`, `enabled`, `allow_withdraw`, `remark`)
VALUES
(0, 'PLAN_TEMPLATE_APPLY', '预案模板使用申请审批', '应急预案', 1, 1, '机构人员提交预案模板使用申请后由本级审核授权');

INSERT INTO `emg_approval_flow_node`
(`flow_id`, `step_no`, `node_name`, `approver_type`, `approver_value`, `pass_opinion_required`, `reject_opinion_required`)
SELECT f.`flow_id`, 1, '模板申请审核', 'PERMISSION', 'plan:template:approve', 0, 1
FROM `emg_approval_flow_def` f
WHERE f.`org_id` = 0 AND f.`biz_type` = 'PLAN_TEMPLATE_APPLY' AND f.`deleted` = 0
  AND NOT EXISTS (
      SELECT 1 FROM `emg_approval_flow_node` n
      WHERE n.`flow_id` = f.`flow_id` AND n.`step_no` = 1 AND n.`deleted` = 0
  );

-- 通知模板与规则：模板使用申请待审核
INSERT INTO `emg_template`
(`org_id`, `template_type`, `template_code`, `template_name`, `title_template`, `content_template`, `headers`, `description`, `enabled`)
SELECT 0, 'NOTICE', 'PLAN_TEMPLATE_APPLY_SUBMIT', '模板使用申请待审核',
       '{orgName} 模板使用申请 {applyNo} 待审核',
       '{applicant} 申请使用预案模板 {templateName}（有效期至 {validUntil}），请及时审核。',
       NULL, '预案模板使用申请提交后通知本级审核人', 1
WHERE NOT EXISTS (
    SELECT 1 FROM `emg_template`
    WHERE `org_id` = 0 AND `template_type` = 'NOTICE' AND `template_code` = 'PLAN_TEMPLATE_APPLY_SUBMIT' AND `deleted` = 0
);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'PLAN_TEMPLATE_APPLY_SUBMIT', '模板使用申请待审核', '应急预案', 'INFO', 1, NULL, NULL, 'SITE', 0, NULL, 17, '预案模板使用申请提交后提醒本级审核人', 0
WHERE NOT EXISTS (
    SELECT 1 FROM `emg_duty_notice_rule`
    WHERE `scene_code` = 'PLAN_TEMPLATE_APPLY_SUBMIT' AND `org_id` = 0
);

-- 5. 字典项补齐：交通部十类及典型场景全量事件类别（保留已有值不覆盖）
INSERT IGNORE INTO `sys_dict_data` (`org_id`, `dict_type`, `dict_label`, `dict_value`, `sort_order`, `status`) VALUES
(0, 'emg_event_type', '交通事故', '交通事故', 1, 1),
(0, 'emg_event_type', '恶劣天气', '恶劣天气', 2, 1),
(0, 'emg_event_type', '交通拥堵', '交通拥堵', 3, 1),
(0, 'emg_event_type', '施工养护', '施工养护', 4, 1),
(0, 'emg_event_type', '大型活动', '大型活动', 5, 1),
(0, 'emg_event_type', '隧道事故', '隧道事故', 6, 1),
(0, 'emg_event_type', '桥梁事故', '桥梁事故', 7, 1),
(0, 'emg_event_type', '水毁灾害', '水毁灾害', 8, 1),
(0, 'emg_event_type', '危险货物运输', '危险货物运输', 9, 1),
(0, 'emg_event_type', '公共卫生事件', '公共卫生事件', 10, 1),
(0, 'emg_event_type', '社会安全事件', '社会安全事件', 11, 1),
(0, 'emg_event_type', '重点物资运输', '重点物资运输', 12, 1),
(0, 'emg_event_type', '枢纽人员疏散', '枢纽人员疏散', 13, 1),
(0, 'emg_event_type', '设施故障', '设施故障', 14, 1),
(0, 'emg_event_type', '综合', '综合', 15, 1),
(0, 'emg_event_type', '其他', '其他', 99, 1);

-- 6. 省级四大类标准共享模板预置（org_id = 1, PUBLISHED, ALL, SYSTEM）
INSERT INTO `emg_plan_template`
(`org_id`, `template_code`, `template_name`, `category`, `event_type`, `levels`, `impacts`, `impact_scope`,
 `roads`, `direction`, `region`, `env_factors`, `keywords`, `version`, `status`, `share_scope`, `data_source`,
 `effective_date`, `usage_count`, `owner_name`, `description`,
 `nodes_json`, `tasks_json`, `resources_json`, `staff_json`, `variables_json`, `deleted`)
SELECT 1, 'MB-PROV-STD-01', '省级高速公路恶劣天气应急预案标准模板', '专项预案', '恶劣天气',
       'Ⅰ级,Ⅱ级,Ⅲ级,Ⅳ级', '路段封闭,缓行拥堵', '区域级',
       '全省高速公路主干线', '双向', '全省路网', '大雾,暴雪,结冰,强降雨', '恶劣天气,除雪融冰,交通诱导,路段封闭',
       'V1.0', 'PUBLISHED', 'ALL', 'SYSTEM', CURDATE(), 0, '省级应急办',
       '适用于暴雪、团雾、结冰、强降雨等恶劣天气下的分级预警、路段管控、除雪融冰与区域联动诱导。',
       '[{"no":1,"name":"气象预警研判与响应启动","owner":"省级值班指挥长","duration":"15分钟","action":"核实气象与路况监测信息，按预警等级启动对应应急响应"},{"no":2,"name":"路段封闭与分流管控","owner":"路段监控与路政","duration":"30分钟","action":"协同交警实施收费站管控、主线分流与可变情报板预警发布"},{"no":3,"name":"除雪融冰与滞留保障","owner":"养护抢险队伍","duration":"120分钟","action":"组织融雪撒布与清障作业，落实服务区及收费站滞留人员保暖补给"},{"no":4,"name":"路况评估与双向反馈解除","owner":"应急指挥中心","duration":"30分钟","action":"复核路面通行条件，按双向反馈机制逐步解除管制并归档复盘"}]',
       '[{"no":1,"task":"发布恶劣天气分级预警及沿线可变情报板提示","owner":"监控中心","limit":"15分钟","standard":"覆盖受影响路段全部收费站与枢纽情报板"},{"no":2,"task":"执行路段封闭、近端分流与远端区域交通诱导","owner":"路政协同交警","limit":"30分钟","standard":"分流点警示布控规范，无次生拥堵"},{"no":3,"task":"开展机械除雪融冰与重点桥隧防滑处置","owner":"养护抢险队","limit":"120分钟","standard":"满足安全行车摩擦系数要求"}]',
       '[{"materialName":"融雪剂","quantity":20,"unit":"吨","note":"按降雪等级前置布防"},{"materialName":"防滑料","quantity":30,"unit":"吨","note":"急弯陡坡桥隧口预置"},{"materialName":"反光锥桶","quantity":100,"unit":"个","note":"分流管控点布设"}]',
       '[{"role":"现场指挥长","count":1,"qualification":"中级以上应急指挥资格"},{"role":"养护除雪抢险队员","count":8,"qualification":"特种作业及道路安全培训合格"},{"role":"监控诱导员","count":2,"qualification":"路网调度值守上岗证"}]',
       '[{"key":"warningLevelMechanism","label":"预警等级机制","defaultValue":"蓝/黄/橙/红四级联动响应","required":true},{"key":"sectionClosurePlan","label":"路段封闭方案","defaultValue":"收费站入口限行+主线枢纽分流","required":true},{"key":"regionalGuidancePlan","label":"区域交通诱导方案","defaultValue":"跨路段情报板联动+导航平台同步推送","required":true},{"key":"twoWayFeedbackReq","label":"双向反馈要求","defaultValue":"每30分钟上报路面状态与滞留车辆数","required":true}]',
       0
WHERE NOT EXISTS (SELECT 1 FROM `emg_plan_template` WHERE `template_code` = 'MB-PROV-STD-01' AND `deleted` = 0);

INSERT INTO `emg_plan_template`
(`org_id`, `template_code`, `template_name`, `category`, `event_type`, `levels`, `impacts`, `impact_scope`,
 `roads`, `direction`, `region`, `env_factors`, `keywords`, `version`, `status`, `share_scope`, `data_source`,
 `effective_date`, `usage_count`, `owner_name`, `description`,
 `nodes_json`, `tasks_json`, `resources_json`, `staff_json`, `variables_json`, `deleted`)
SELECT 1, 'MB-PROV-STD-02', '省级高速公路交通事故应急预案标准模板', '专项预案', '交通事故',
       'Ⅰ级,Ⅱ级,Ⅲ级,Ⅳ级', '车道阻断,人员伤亡', '路段级',
       '全省高速公路主干线', '单向', '全省路网', '夜间,雨雾,长大下坡', '交通事故,快速清障,伤员救治,临时管制',
       'V1.0', 'PUBLISHED', 'ALL', 'SYSTEM', CURDATE(), 0, '省级应急办',
       '适用于高速公路多车追尾、侧翻及人员伤亡事故的先期警戒、专用通道保障、联合救援与快速清障复通。',
       '[{"no":1,"name":"接警核实与先期安全布控","owner":"路段监控与巡查","duration":"10分钟","action":"锁定桩号与伤亡情况，上游规范布设警示区防止二次事故"},{"no":2,"name":"开辟救援专用车道与联合施救","owner":"现场指挥与交警医疗","duration":"20分钟","action":"管控应急车道保障120/消防/清障车辆快速抵近"},{"no":3,"name":"现场勘查清障与路面清理","owner":"清障救援队伍","duration":"60分钟","action":"拖移事故车辆、清理散落物与油污并修复受损交安设施"},{"no":4,"name":"解除临时管制与信息续报","owner":"应急指挥中心","duration":"15分钟","action":"确认路面达标后有序放行，完成事故闭环续报"}]',
       '[{"no":1,"task":"上游安全警戒区布设与来车预警引导","owner":"路政巡查队","limit":"15分钟","standard":"警示区长度符合高速公路养护安全作业规程"},{"no":2,"task":"开辟事故救援专用车道并对接医疗消防","owner":"现场指挥员","limit":"20分钟","standard":"救援通道全程畅通无社会车辆占用"},{"no":3,"task":"事故车辆拖离与路面遗撒清理","owner":"清障救援中队","limit":"60分钟","standard":"路面无残留油污与尖锐杂物"}]',
       '[{"materialName":"清障救援车","quantity":2,"unit":"台","note":"重型及平板清障车联动"},{"materialName":"反光锥桶","quantity":80,"unit":"个","note":"上游渐变段安全布控"},{"materialName":"吸油毡与急救包","quantity":10,"unit":"套","note":"防油污扩散及先期止血救护"}]',
       '[{"role":"现场指挥员","count":1,"qualification":"熟悉一路三方联勤联动机制"},{"role":"清障救援操作员","count":4,"qualification":"清障作业及高危路段安全证"},{"role":"路政安全警戒员","count":2,"qualification":"交通执法及现场布控培训合格"}]',
       '[{"key":"accidentZone","label":"事故预案区域","defaultValue":"事故点上游2公里至下游500米管控区","required":true},{"key":"accidentSection","label":"事故路段","defaultValue":"按实际桩号区间填写","required":true},{"key":"dedicatedRescueLane","label":"事故专用车道","defaultValue":"应急车道全程管控为救援专用通道","required":true},{"key":"tempControlMeasures","label":"临时管制措施","defaultValue":"压缩受阻车道、必要时主线间断放行或收费站分流","required":true}]',
       0
WHERE NOT EXISTS (SELECT 1 FROM `emg_plan_template` WHERE `template_code` = 'MB-PROV-STD-02' AND `deleted` = 0);

INSERT INTO `emg_plan_template`
(`org_id`, `template_code`, `template_name`, `category`, `event_type`, `levels`, `impacts`, `impact_scope`,
 `roads`, `direction`, `region`, `env_factors`, `keywords`, `version`, `status`, `share_scope`, `data_source`,
 `effective_date`, `usage_count`, `owner_name`, `description`,
 `nodes_json`, `tasks_json`, `resources_json`, `staff_json`, `variables_json`, `deleted`)
SELECT 1, 'MB-PROV-STD-03', '省级公路施工与养护应急预案标准模板', '现场处置方案', '施工养护',
       'Ⅱ级,Ⅲ级,Ⅳ级', '车道压缩,作业区拥堵', '路段级',
       '全省高速及国省干线', '单向', '全省路网', '大流量,夜间施工,弯道桥隧', '施工养护,占道作业,车道关闭,保通保畅',
       'V1.0', 'PUBLISHED', 'ALL', 'SYSTEM', CURDATE(), 0, '省级应急办',
       '适用于公路大中修、桥梁加固、路面病害抢修等占道施工期间突发拥堵或作业区险情的应急处置与保畅。',
       '[{"no":1,"name":"施工区险情识别与作业暂停","owner":"施工安全负责人","duration":"10分钟","action":"发现拥堵溢出或闯入险情时立即暂停占道作业并撤离人员"},{"no":2,"name":"动态调整占道与车道开放方案","owner":"路段路政与养护","duration":"20分钟","action":"压缩非必要占道区域，必要时临时恢复通行车道疏导车流"},{"no":3,"name":"远端诱导分流与防闯入加固","owner":"监控与交通协管","duration":"30分钟","action":"联动情报板与导航发布施工缓行提示，增设防撞缓冲设施"},{"no":4,"name":"秩序恢复与施工安全复核","owner":"施工监管单位","duration":"20分钟","action":"拥堵消散并复核安全布控达标后方可恢复作业"}]',
       '[{"no":1,"task":"核查施工控制区标志标牌及防撞设施完整性","owner":"施工安全员","limit":"15分钟","standard":"警告区、上游过渡区、缓冲区长度全部达标"},{"no":2,"task":"执行应急撤场或临时借道保通措施","owner":"养护施工队","limit":"30分钟","standard":"20分钟内具备恢复至少1条机动车道通行能力"}]',
       '[{"materialName":"防撞缓冲车","quantity":1,"unit":"台","note":"作业区上游防闯入保护"},{"materialName":"移动 LED 导向屏","quantity":2,"unit":"套","note":"提前500米变道诱导"},{"materialName":"反光水马与锥桶","quantity":120,"unit":"个","note":"物理隔离施工区"}]',
       '[{"role":"施工安全指挥员","count":1,"qualification":"公路水运施工安全员证"},{"role":"现场交通引导员","count":4,"qualification":"占道作业安全交底合格"}]',
       '[{"key":"constructionSection","label":"施工路段","defaultValue":"按涉路施工许可桩号范围填写","required":true},{"key":"constructionImpactScope","label":"施工影响范围","defaultValue":"作业区上游3公里缓行影响带","required":true},{"key":"laneClosurePlan","label":"公路占用与车道关闭方案","defaultValue":"单幅封闭行车道、保留超车道通行，高峰期暂停占道","required":true}]',
       0
WHERE NOT EXISTS (SELECT 1 FROM `emg_plan_template` WHERE `template_code` = 'MB-PROV-STD-03' AND `deleted` = 0);

INSERT INTO `emg_plan_template`
(`org_id`, `template_code`, `template_name`, `category`, `event_type`, `levels`, `impacts`, `impact_scope`,
 `roads`, `direction`, `region`, `env_factors`, `keywords`, `version`, `status`, `share_scope`, `data_source`,
 `effective_date`, `usage_count`, `owner_name`, `description`,
 `nodes_json`, `tasks_json`, `resources_json`, `staff_json`, `variables_json`, `deleted`)
SELECT 1, 'MB-PROV-STD-04', '省级大型活动与节假日保畅应急预案标准模板', '专项预案', '大型活动',
       'Ⅱ级,Ⅲ级,Ⅳ级', '大流量缓行,站口排队', '区域级',
       '重点景区及枢纽连接线', '双向', '全省重点枢纽与景区周边', '高峰潮汐流,客流聚集', '大型活动,节假日保畅,封闭路段,交通干预',
       'V1.0', 'PUBLISHED', 'ALL', 'SYSTEM', CURDATE(), 0, '省级应急办',
       '适用于重大节假日、大型文体展会及重点景区大客流引发的路网饱和、收费站排队倒灌的协同保畅处置。',
       '[{"no":1,"name":"流量监测预警与分级前置备勤","owner":"路网监测中心","duration":"15分钟","action":"实时监测收费站与主线饱和度，达到阈值立即激活保畅专班"},{"no":2,"name":"收费站潮汐车道与外围分流","owner":"收费运营与交警","duration":"20分钟","action":"开启复式发卡/潮汐通道，实施外围干线分流与近端限流"},{"no":3,"name":"封闭路段管控与周边交通干预","owner":"现场联合指挥部","duration":"30分钟","action":"按活动安保要求实施临时封闭路段管制与摆渡接驳引导"},{"no":4,"name":"散场高峰疏导与常态恢复","owner":"应急指挥中心","duration":"45分钟","action":"动态放行散场车流，路网恢复自由流后解除临时干预措施"}]',
       '[{"no":1,"task":"开启收费站全部应急复式车道并增派疏导员","owner":"收费站保畅组","limit":"15分钟","standard":"站口排队长度控制在安全阈值以内"},{"no":2,"task":"落实活动封闭路段警戒与周边替代路线诱导","owner":"路政协同交警","limit":"20分钟","standard":"沿线指示清晰，无车辆误入封闭区"}]',
       '[{"materialName":"移动便携式收费终端","quantity":4,"unit":"套","note":"收费广场复式放行"},{"materialName":"扩音引导及反光背心","quantity":20,"unit":"套","note":"现场客流车流疏导"},{"materialName":"临时绕行提示牌","quantity":16,"unit":"块","note":"关键交叉口与枢纽前置摆放"}]',
       '[{"role":"保畅联合指挥长","count":1,"qualification":"熟悉区域路网协同调度"},{"role":"现场交通疏导员","count":6,"qualification":"大客流疏导与应急处置培训合格"},{"role":"清障前置备勤员","count":2,"qualification":"主线快处快撤驻点值守"}]',
       '[{"key":"eventArea","label":"大型活动区域","defaultValue":"活动核心场馆及周边5公里路网","required":true},{"key":"eventImpactScope","label":"影响范围","defaultValue":"关联高速收费站、连接线及周边主干道","required":true},{"key":"closedSections","label":"封闭路段","defaultValue":"按公安交管通告明确的管制路段填写","required":true},{"key":"surroundingIntervention","label":"周边临时交通干预措施","defaultValue":"外围远端分流、潮汐车道开启、货车限时绕行","required":true}]',
       0
WHERE NOT EXISTS (SELECT 1 FROM `emg_plan_template` WHERE `template_code` = 'MB-PROV-STD-04' AND `deleted` = 0);

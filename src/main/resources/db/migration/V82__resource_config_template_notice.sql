-- 应急资源统一配置、统一模板与流程通知。

CREATE TABLE `emg_resource_setting` (
    `setting_id`      bigint   NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`          bigint   NOT NULL COMMENT '机构ID',
    `cert_warn_days`  int      NOT NULL DEFAULT 60 COMMENT '资质到期提醒提前天数',
    `check_cycle`     varchar(20) NOT NULL DEFAULT 'NONE' COMMENT '盘点周期 NONE/MONTHLY/QUARTERLY',
    `last_check_date` date     DEFAULT NULL COMMENT '最近自动生成盘点单日期',
    `create_by`       bigint   DEFAULT NULL COMMENT '创建者',
    `create_time`     datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`       bigint   DEFAULT NULL COMMENT '更新者',
    `update_time`     datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`         int      NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`setting_id`) USING BTREE,
    UNIQUE KEY `uk_resource_setting_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急资源统一配置';

CREATE TABLE `emg_template` (
    `template_id`      bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`           bigint       NOT NULL DEFAULT 0 COMMENT '机构ID，0为全局模板',
    `template_type`    varchar(20)  NOT NULL COMMENT '类型 NOTICE/IMPORT/PLAN/REPORT',
    `template_code`    varchar(80)  NOT NULL COMMENT '模板编码',
    `template_name`    varchar(150) NOT NULL COMMENT '模板名称',
    `title_template`   varchar(300) DEFAULT NULL COMMENT '标题模板（通知）',
    `content_template` varchar(1000) DEFAULT NULL COMMENT '内容模板（通知）',
    `headers`          varchar(500) DEFAULT NULL COMMENT '表头（导入）',
    `description`      varchar(500) DEFAULT NULL COMMENT '说明',
    `enabled`          int          NOT NULL DEFAULT 1 COMMENT '是否启用 1是 0否',
    `create_by`        bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`      datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`        bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`      datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`          int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`template_id`) USING BTREE,
    UNIQUE KEY `uk_template_code` (`org_id`, `template_type`, `template_code`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='业务模板统一配置';

INSERT INTO `emg_template`
(`org_id`, `template_type`, `template_code`, `template_name`, `title_template`, `content_template`, `headers`, `description`, `enabled`)
VALUES
(0, 'NOTICE', 'RESOURCE_CERT_EXPIRING', '资质到期提醒', '{orgName} 资质到期提醒：{count} 项',
 '最近到期 {nearest}。续期流程：人员所属队伍提交更新 → 机构资源管理员审核 → 上传新证书。', NULL,
 '应急人员资质有效期不足配置天数时发送', 1),
(0, 'NOTICE', 'RESOURCE_STOCK_APPROVAL', '出入库待审批', '{orgName} 有 {count} 笔出入库待审批',
 '{operator} 提交的 {materialName} {quantity}{unit} 等待审批，请及时处理。', NULL,
 '入库或出库单提交后通知审批人', 1),
(0, 'NOTICE', 'RESOURCE_TRANSFER_APPROVAL', '调拨待审批', '{orgName} 有 {count} 笔调拨待审批',
 '{applicant} 申请将 {materialName} {quantity}{unit} 调往 {toLocation}，请及时审批。', NULL,
 '调拨申请提交后通知调出机构审批人', 1),
(0, 'NOTICE', 'RESOURCE_CHECK_DIFF', '盘点差异待审批', '{orgName} 盘点差异待审批',
 '{warehouseName} 盘点发现 {diffCount} 项差异，请审批调整。', NULL,
 '盘点存在差异时通知审批人', 1),
(0, 'NOTICE', 'RESOURCE_CHECK_TASK', '周期盘点任务', '{orgName} 已生成周期盘点任务',
 '{warehouseName} 已生成盘点单 {checkNo}，请安排盘点。', NULL,
 '按配置的盘点周期自动生成盘点单时发送', 1),
(0, 'IMPORT', 'RESOURCE_ORG_IMPORT', '应急机构导入模板',
 NULL, NULL, '机构名称,机构类型,统一社会信用代码,地址,联系电话,负责人,负责人职务,核心职能,覆盖范围,事件类型,人员规模',
 '应急机构 CSV 导入表头', 1),
(0, 'IMPORT', 'RESOURCE_STAFF_IMPORT', '应急人员导入模板',
 NULL, NULL, '姓名,性别,出生年月,联系电话,岗位,人员状态,所属队伍,身份证号',
 '应急人员 CSV 导入表头', 1),
(0, 'IMPORT', 'RESOURCE_VEHICLE_IMPORT', '运输车辆导入模板',
 NULL, NULL, '车牌号,车辆类型,载重能力,所属企业,驾驶员,车辆状态,当前位置,保险到期,年检到期',
 '运输车辆 CSV 导入表头', 1);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'RESOURCE_STOCK_APPROVAL', '出入库待审批', '应急资源', 'WARN', 1,
       'BUSINESS_ADMIN,DUTY_LEADER', NULL, 'SITE', 0, NULL, 9, '出入库单提交后提醒审批人', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'RESOURCE_STOCK_APPROVAL' AND `org_id` = 0);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'RESOURCE_TRANSFER_APPROVAL', '调拨待审批', '应急资源', 'WARN', 1,
       'BUSINESS_ADMIN,DUTY_LEADER', NULL, 'SITE', 0, NULL, 10, '调拨申请提交后提醒调出机构审批人', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'RESOURCE_TRANSFER_APPROVAL' AND `org_id` = 0);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'RESOURCE_CHECK_DIFF', '盘点差异待审批', '应急资源', 'WARN', 1,
       'BUSINESS_ADMIN,DUTY_LEADER', NULL, 'SITE', 0, NULL, 11, '盘点存在差异时提醒审批人', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'RESOURCE_CHECK_DIFF' AND `org_id` = 0);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`, `receiver_user_ids`,
 `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`, `deleted`)
SELECT 0, 'RESOURCE_CHECK_TASK', '周期盘点任务', '应急资源', 'INFO', 1,
       'BUSINESS_ADMIN,DUTY_LEADER', NULL, 'SITE', 0, NULL, 12, '按周期自动生成盘点单时提醒', 0
WHERE NOT EXISTS (SELECT 1 FROM `emg_duty_notice_rule` WHERE `scene_code` = 'RESOURCE_CHECK_TASK' AND `org_id` = 0);

INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
VALUES (7390, 70, 10, '保存资源配置', 'F', 'resource:setting:edit', 1, 1),
       (7391, 70, 11, '维护业务模板', 'F', 'resource:template:edit', 1, 1);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id FROM `sys_role` r JOIN `sys_menu` m
WHERE r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN')
  AND m.menu_id IN (7390, 7391)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);

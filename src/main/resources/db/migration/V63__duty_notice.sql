-- 通用站内通知：一套规则 + 一张投递记录，各业务功能复用。
-- 规则中 org_id = 0 为系统默认，机构修改后存本机构一行；查询时机构行优先、缺省回退默认。

CREATE TABLE `emg_duty_notice_rule` (
    `rule_id`            bigint       NOT NULL AUTO_INCREMENT COMMENT '规则ID',
    `org_id`             bigint       NOT NULL DEFAULT 0 COMMENT '机构ID，0表示系统默认',
    `scene_code`         varchar(48)  NOT NULL COMMENT '场景编码',
    `scene_name`         varchar(64)  NOT NULL COMMENT '场景名称',
    `module`             varchar(32)  NOT NULL DEFAULT '应急值守' COMMENT '所属模块',
    `level`              varchar(16)  NOT NULL DEFAULT 'INFO' COMMENT '级别：INFO提示/WARN提醒/DANGER紧急',
    `enabled`            tinyint      NOT NULL DEFAULT 1 COMMENT '是否启用：1是，0否',
    `receiver_roles`     varchar(255)          DEFAULT NULL COMMENT '接收角色编码，逗号分隔',
    `receiver_user_ids`  varchar(512)          DEFAULT NULL COMMENT '指定接收人ID，逗号分隔',
    `channels`           varchar(128) NOT NULL DEFAULT 'SITE' COMMENT '通知方式，逗号分隔：SITE站内信/SMS短信/EMAIL邮件/WECHAT企业微信',
    `escalate_minutes`   int          NOT NULL DEFAULT 0 COMMENT '超时升级分钟数，0表示不升级',
    `escalate_roles`     varchar(255)          DEFAULT NULL COMMENT '升级接收角色编码，逗号分隔',
    `sort_order`         int          NOT NULL DEFAULT 0 COMMENT '排序',
    `description`        varchar(255)          DEFAULT NULL COMMENT '场景说明',
    `create_by`          bigint                DEFAULT NULL COMMENT '创建者',
    `create_time`        datetime              DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`          bigint                DEFAULT NULL COMMENT '更新者',
    `update_time`        datetime              DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`            int          NOT NULL DEFAULT 0 COMMENT '是否删除：0否，1是',
    PRIMARY KEY (`rule_id`) USING BTREE,
    UNIQUE KEY `uk_duty_notice_rule` (`org_id`, `scene_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-通知规则';

CREATE TABLE `emg_duty_notice` (
    `notice_id`    bigint       NOT NULL AUTO_INCREMENT COMMENT '通知ID',
    `org_id`       bigint       NOT NULL COMMENT '所属机构ID',
    `receiver_id`  bigint       NOT NULL COMMENT '接收人ID',
    `scene_code`   varchar(48)  NOT NULL COMMENT '场景编码',
    `level`        varchar(16)  NOT NULL DEFAULT 'INFO' COMMENT '级别：INFO提示/WARN提醒/DANGER紧急',
    `title`        varchar(200) NOT NULL COMMENT '标题',
    `content`      varchar(500)          DEFAULT NULL COMMENT '内容',
    `biz_type`     varchar(48)           DEFAULT NULL COMMENT '关联业务类型',
    `biz_id`       bigint                DEFAULT NULL COMMENT '关联业务ID',
    `biz_path`     varchar(200)          DEFAULT NULL COMMENT '前端跳转路径',
    `dedup_key`    varchar(160) NOT NULL COMMENT '去重键：同一接收人同一事件只通知一次',
    `read_flag`    tinyint      NOT NULL DEFAULT 0 COMMENT '是否已读：1是，0否',
    `read_at`      datetime              DEFAULT NULL COMMENT '阅读时间',
    `create_by`    bigint                DEFAULT NULL COMMENT '创建者',
    `create_time`  datetime              DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`    bigint                DEFAULT NULL COMMENT '更新者',
    `update_time`  datetime              DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      int          NOT NULL DEFAULT 0 COMMENT '是否删除：0否，1是',
    PRIMARY KEY (`notice_id`) USING BTREE,
    UNIQUE KEY `uk_duty_notice_dedup` (`receiver_id`, `dedup_key`),
    KEY `idx_duty_notice_receiver` (`receiver_id`, `read_flag`, `create_time`),
    KEY `idx_duty_notice_org_scene` (`org_id`, `scene_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-站内通知';

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`, `receiver_roles`,
 `receiver_user_ids`, `channels`, `escalate_minutes`, `escalate_roles`, `sort_order`, `description`)
VALUES
(0, 'HANDOVER_SUBMIT', '交接待审核', '应急值守', 'WARN', 1, NULL, NULL, 'SITE', 0, NULL, 1,
 '交班人提交交接单后通知审核人'),
(0, 'HANDOVER_APPROVED', '交接待签字', '应急值守', 'WARN', 1, NULL, NULL, 'SITE', 0, NULL, 2,
 '审核通过后通知接班值班长核对签字'),
(0, 'HANDOVER_RETURNED', '交接退回补正', '应急值守', 'WARN', 1, NULL, NULL, 'SITE', 0, NULL, 3,
 '审核或接班退回后通知交班人补正'),
(0, 'HANDOVER_OVERDUE', '交接超时未处理', '应急值守', 'DANGER', 1, NULL, NULL, 'SITE', 30, 'BUSINESS_ADMIN', 4,
 '超过确认截止时间仍未审核或签字，超时后升级机构管理员'),
(0, 'PATROL_OVERDUE', '巡查到点未执行', '应急值守', 'WARN', 1, 'DUTY_LEADER', NULL, 'SITE', 0, NULL, 5,
 '巡查任务超过计划时间仍未执行'),
(0, 'PATROL_RECTIFY_DUE', '巡查整改到期', '应急值守', 'DANGER', 1, 'DUTY_LEADER', NULL, 'SITE', 0, NULL, 6,
 '巡查发现的问题超过整改时限');

INSERT INTO `sys_menu`
(`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`, `is_cache`)
VALUES
(7011, 70, 12, '维护通知规则', 'F', NULL, NULL, 'emg:config:duty:notice:edit', NULL, 0, 1, 0);

-- 已有管理员角色（拥有“保存考勤规则”的角色）补授新按钮权限；新建机构由 OrgRoleBaseline 按 emg:config: 前缀自动授予。
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT DISTINCT `role_id`, 7011 FROM `sys_role_menu` WHERE `menu_id` = 7003;

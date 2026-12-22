-- 值班值守业务闭环升级：收发文支持系统内机构来文/主送与跨机构下发签收，并初始化相关数据字典。
-- 1) emg_duty_document 补充 counterparty_org_id、source_document_id、source_org_id 及索引；
-- 2) 新建跨机构下发签收表 emg_duty_document_org_dispatch；
-- 3) 幂等初始化收发文分类、天气预警类型与等级 3 组系统字典。

ALTER TABLE `emg_duty_document`
    ADD COLUMN `counterparty_org_id` BIGINT DEFAULT NULL COMMENT '系统内来文/主送机构ID（外部单位为NULL）' AFTER `counterparty_unit`,
    ADD COLUMN `source_document_id` BIGINT DEFAULT NULL COMMENT '跨机构下发来源发文ID' AFTER `counterparty_org_id`,
    ADD COLUMN `source_org_id` BIGINT DEFAULT NULL COMMENT '跨机构下发来源机构ID' AFTER `source_document_id`,
    ADD KEY `idx_duty_document_counterparty_org` (`counterparty_org_id`),
    ADD KEY `idx_duty_document_source` (`source_document_id`);

CREATE TABLE IF NOT EXISTS `emg_duty_document_org_dispatch` (
    `dispatch_id`        bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `document_id`        bigint       NOT NULL COMMENT '发文ID',
    `from_org_id`        bigint       NOT NULL COMMENT '发文机构ID',
    `to_org_id`          bigint       NOT NULL COMMENT '接收机构ID',
    `to_org_name`        varchar(120) NOT NULL COMMENT '接收机构名称快照',
    `target_document_id` bigint       NOT NULL COMMENT '接收机构自动生成的收文ID',
    `status`             varchar(20)  NOT NULL DEFAULT 'SENT' COMMENT 'SENT待签收/ACKNOWLEDGED已签收',
    `ack_by`             bigint       DEFAULT NULL COMMENT '签收人ID',
    `ack_by_name`        varchar(100) DEFAULT NULL COMMENT '签收人姓名',
    `ack_at`             datetime     DEFAULT NULL COMMENT '签收时间',
    `ack_remark`         varchar(500) DEFAULT NULL COMMENT '签收说明',
    `create_by`          bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`        datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`          bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`        datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`            int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`dispatch_id`) USING BTREE,
    UNIQUE KEY `uk_duty_doc_org_dispatch` (`document_id`, `to_org_id`),
    KEY `idx_duty_doc_org_dispatch_target` (`target_document_id`),
    KEY `idx_duty_doc_org_dispatch_to_org` (`to_org_id`, `status`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='收发文跨机构下发签收';

-- 字典类型：幂等插入，避免与既有唯一键冲突
INSERT INTO `sys_dict_type` (`dict_type`, `dict_name`, `status`)
SELECT 'emg_duty_doc_category', '收发文分类', 1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_type` WHERE `dict_type` = 'emg_duty_doc_category');

INSERT INTO `sys_dict_type` (`dict_type`, `dict_name`, `status`)
SELECT 'emg_weather_warning_type', '天气预警类型', 1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_type` WHERE `dict_type` = 'emg_weather_warning_type');

INSERT INTO `sys_dict_type` (`dict_type`, `dict_name`, `status`)
SELECT 'emg_weather_warning_level', '天气预警等级', 1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `sys_dict_type` WHERE `dict_type` = 'emg_weather_warning_level');

-- 字典数据：幂等插入，避免与 (dict_type, dict_value) 唯一键冲突
INSERT INTO `sys_dict_data` (`dict_type`, `dict_label`, `dict_value`, `sort_order`, `status`)
SELECT t.dict_type, t.dict_label, t.dict_value, t.sort_order, 1
FROM (
    SELECT 'emg_duty_doc_category' AS dict_type, '通知公告' AS dict_label, '通知公告' AS dict_value, 1 AS sort_order
    UNION ALL SELECT 'emg_duty_doc_category', '会议纪要', '会议纪要', 2
    UNION ALL SELECT 'emg_duty_doc_category', '应急指令', '应急指令', 3
    UNION ALL SELECT 'emg_duty_doc_category', '工作简报', '工作简报', 4
    UNION ALL SELECT 'emg_duty_doc_category', '请示报告', '请示报告', 5
    UNION ALL SELECT 'emg_duty_doc_category', '函件', '函件', 6
    UNION ALL SELECT 'emg_weather_warning_type', '暴雨', '暴雨', 1
    UNION ALL SELECT 'emg_weather_warning_type', '暴雪', '暴雪', 2
    UNION ALL SELECT 'emg_weather_warning_type', '大雾', '大雾', 3
    UNION ALL SELECT 'emg_weather_warning_type', '道路结冰', '道路结冰', 4
    UNION ALL SELECT 'emg_weather_warning_type', '大风', '大风', 5
    UNION ALL SELECT 'emg_weather_warning_type', '雷电', '雷电', 6
    UNION ALL SELECT 'emg_weather_warning_type', '高温', '高温', 7
    UNION ALL SELECT 'emg_weather_warning_type', '沙尘暴', '沙尘暴', 8
    UNION ALL SELECT 'emg_weather_warning_level', '蓝色预警', '蓝色预警', 1
    UNION ALL SELECT 'emg_weather_warning_level', '黄色预警', '黄色预警', 2
    UNION ALL SELECT 'emg_weather_warning_level', '橙色预警', '橙色预警', 3
    UNION ALL SELECT 'emg_weather_warning_level', '红色预警', '红色预警', 4
) t
WHERE NOT EXISTS (
    SELECT 1 FROM `sys_dict_data` d
    WHERE d.`dict_type` = t.dict_type AND d.`dict_value` = t.dict_value
);

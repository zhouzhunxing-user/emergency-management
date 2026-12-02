-- WP-03 外部能力接入层：统一入站同步日志、出站调用日志，以及外部接入页面按钮。

CREATE TABLE `emg_integration_sync_log` (
    `log_id`         bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `capability`     varchar(40)  NOT NULL COMMENT '能力编码，见 ExternalCapability',
    `batch_no`       varchar(80)  DEFAULT NULL COMMENT '外部批次号',
    `total_count`    int          NOT NULL DEFAULT 0 COMMENT '总条数',
    `success_count`  int          NOT NULL DEFAULT 0 COMMENT '成功条数',
    `fail_count`     int          NOT NULL DEFAULT 0 COMMENT '失败条数',
    `status`         varchar(20)  NOT NULL COMMENT '结果 SUCCESS/PARTIAL/FAILED',
    `error_msg`      varchar(1000) DEFAULT NULL COMMENT '失败行号与原因',
    `payload_digest` varchar(64)  DEFAULT NULL COMMENT '请求报文摘要 SHA-256',
    `received_at`    datetime     NOT NULL COMMENT '接收时间',
    `create_by`      bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`    datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`      bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`    datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`        int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`log_id`) USING BTREE,
    KEY `idx_integration_sync_capability` (`capability`, `received_at`),
    KEY `idx_create_time` (`create_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '外部能力接入-入站同步日志';

CREATE TABLE `emg_integration_outbound_log` (
    `log_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `capability` varchar(40)  NOT NULL COMMENT '能力编码，见 ExternalCapability',
    `biz_type`   varchar(40)  DEFAULT NULL COMMENT '业务类型',
    `biz_id`     bigint       DEFAULT NULL COMMENT '业务ID',
    `receivers`  varchar(500) DEFAULT NULL COMMENT '接收方',
    `content`    varchar(1000) DEFAULT NULL COMMENT '发送内容摘要',
    `result`     varchar(20)  NOT NULL COMMENT '结果 SIMULATED/SUCCESS/FAILED',
    `error_msg`  varchar(500) DEFAULT NULL COMMENT '失败原因',
    `created_at` datetime     NOT NULL COMMENT '调用时间',
    `create_by`  bigint       DEFAULT NULL COMMENT '创建者',
    `create_time` datetime    DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`  bigint       DEFAULT NULL COMMENT '更新者',
    `update_time` datetime    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`    int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`log_id`) USING BTREE,
    KEY `idx_integration_outbound_capability` (`capability`, `created_at`),
    KEY `idx_create_time` (`create_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '外部能力接入-出站调用日志';

-- 出入库流水增加来源，物联同步与手工登记可区分
ALTER TABLE `emg_resource_stock_move`
    ADD COLUMN `data_source` varchar(20) NOT NULL DEFAULT 'MANUAL' COMMENT '数据来源 MANUAL/IOT/IMPORT' AFTER `status`;

-- 历史手工填写的物联状态一律置为未接入，此后只能由接入层仓储物联处理器更新
UPDATE `emg_resource_warehouse`
SET `iot_status` = 'UNKNOWN', `last_sync` = NULL
WHERE `deleted` = 0;

-- 业务配置 → 外部接入：查看、手工导入、同步记录
INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`)
VALUES (7501, 70, 20, '查看外部接入', 'F', 'emg:config:integration:view', 0, 1),
       (7502, 70, 21, '手工导入外部数据', 'F', 'emg:config:integration:import', 0, 1),
       (7503, 70, 22, '查看同步记录', 'F', 'emg:config:integration:log', 0, 1);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id
FROM `sys_role` r
         JOIN `sys_menu` m
WHERE r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN')
  AND m.menu_id IN (7501, 7502, 7503)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);

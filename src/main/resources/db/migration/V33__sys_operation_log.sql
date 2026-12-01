-- 审计日志：全系统写操作留痕，收口在 系统管理 → 审计日志。
-- 只可查询、导出、归档，不可修改删除；到期归档后从默认列表隐藏。

CREATE TABLE `sys_operation_log`
(
    `log_id`         bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`         bigint       DEFAULT NULL COMMENT '操作机构ID',
    `org_name`       varchar(100) DEFAULT NULL COMMENT '操作机构名称快照',
    `operator_id`    bigint       DEFAULT NULL COMMENT '操作人ID',
    `operator_name`  varchar(50)  DEFAULT NULL COMMENT '操作人姓名快照',
    `shift_name`     varchar(50)  DEFAULT NULL COMMENT '操作时所属班次快照',
    `module`         varchar(50)  NOT NULL COMMENT '模块：信息记录/值班安排/交接班/通信受理/日常巡查/业务配置/系统管理/认证',
    `action`         varchar(50)  NOT NULL COMMENT '动作：新增/修改/删除/处理/转派/导出/登录/退出/切换单位等',
    `object_type`    varchar(50)  DEFAULT NULL COMMENT '对象类型',
    `object_id`      varchar(64)  DEFAULT NULL COMMENT '对象ID',
    `object_label`   varchar(200) DEFAULT NULL COMMENT '对象标识（业务编号或名称）',
    `summary`        varchar(500) DEFAULT NULL COMMENT '操作摘要',
    `change_content` text COMMENT '提交内容（变更后取值，超长截断）',
    `result`         tinyint      NOT NULL DEFAULT 1 COMMENT '结果 1成功 0失败',
    `error_msg`      varchar(500) DEFAULT NULL COMMENT '失败原因',
    `request_uri`    varchar(200) DEFAULT NULL COMMENT '请求路径',
    `request_method` varchar(10)  DEFAULT NULL COMMENT '请求方法',
    `client_ip`      varchar(64)  DEFAULT NULL COMMENT '客户端IP',
    `duration_ms`    int          DEFAULT NULL COMMENT '耗时毫秒',
    `archived`       tinyint      NOT NULL DEFAULT 0 COMMENT '是否已归档 0否 1是',
    `archived_at`    datetime     DEFAULT NULL COMMENT '归档时间',
    `create_by`      bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`    datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`      bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`    datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`        int          DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`log_id`) USING BTREE,
    KEY `idx_create_time` (`create_time`),
    KEY `idx_operator` (`operator_id`, `create_time`),
    KEY `idx_module_action` (`module`, `action`, `create_time`),
    KEY `idx_archived` (`archived`, `create_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='系统操作审计日志表';

INSERT INTO `sys_menu`
(`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`,
 `status`, `is_cache`)
VALUES
(67, 60, 7, '审计日志', 'M', '/system/audit-logs', 'system/AuditLogView', 'sys:audit:list', 'Tickets', 1, 1, 1),
(6700, 67, 1, '导出日志', 'F', NULL, NULL, 'sys:audit:export', NULL, 0, 1, 0),
(6701, 67, 2, '归档日志', 'F', NULL, NULL, 'sys:audit:archive', NULL, 0, 1, 0);

-- 系统管理员与各级机构管理员：查看、导出、归档。
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
         CROSS JOIN `sys_menu` m
WHERE r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN')
  AND r.`deleted` = 0
  AND r.`status` = 1
  AND m.`menu_id` IN (67, 6700, 6701);

-- 值班长：查看本机构日志并导出，不参与归档。
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
         CROSS JOIN `sys_menu` m
WHERE r.`role_code` = 'DUTY_LEADER'
  AND r.`deleted` = 0
  AND r.`status` = 1
  AND m.`menu_id` IN (67, 6700);

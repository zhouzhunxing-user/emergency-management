-- WP-26 报告表与一张图区域坐标表。

CREATE TABLE `emg_report` (
    `report_id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `report_no`          varchar(40)  NOT NULL COMMENT '报告编号',
    `org_id`             bigint       NOT NULL COMMENT '所属机构',
    `report_type`        varchar(30)  NOT NULL COMMENT '报告类型',
    `title`              varchar(200) NOT NULL COMMENT '标题',
    `period`             varchar(30)  DEFAULT NULL COMMENT '统计或评估期间',
    `related_type`       varchar(20)  DEFAULT NULL COMMENT '关联对象类型',
    `related_id`         bigint       DEFAULT NULL COMMENT '关联对象ID',
    `status`             varchar(20)  NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/CONFIRMED/ARCHIVED',
    `summary`            text         COMMENT '报告摘要',
    `content_json`       longtext     COMMENT '报告正文JSON',
    `data_status_json`   varchar(2000) DEFAULT NULL COMMENT '数据确认状态JSON',
    `source`             varchar(20)  NOT NULL DEFAULT 'GENERATED' COMMENT 'GENERATED/UPLOADED',
    `author_id`          bigint       DEFAULT NULL COMMENT '创建人',
    `author_name`        varchar(50)  DEFAULT NULL COMMENT '创建人姓名',
    `confirmed_by`       bigint       DEFAULT NULL COMMENT '确认人',
    `confirmed_at`       datetime     DEFAULT NULL COMMENT '确认时间',
    `confirm_note`       varchar(500) DEFAULT NULL COMMENT '确认意见',
    `archived_by`        bigint       DEFAULT NULL COMMENT '归档人',
    `archived_at`        datetime     DEFAULT NULL COMMENT '归档时间',
    `version_no`         int          NOT NULL DEFAULT 1 COMMENT '当前版本号',
    `file_attachment_id` bigint       DEFAULT NULL COMMENT '外部报告附件ID',
    `create_by`          bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`        datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`          bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`        datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`            int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`report_id`) USING BTREE,
    UNIQUE KEY `uk_report_no` (`report_no`),
    KEY `idx_report_org` (`org_id`),
    KEY `idx_report_type` (`report_type`),
    KEY `idx_report_related` (`related_type`, `related_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='报告';

CREATE TABLE `emg_report_version` (
    `version_id`   bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `report_id`    bigint       NOT NULL COMMENT '报告ID',
    `version_no`   int          NOT NULL COMMENT '版本号',
    `title`        varchar(200) NOT NULL COMMENT '标题',
    `summary`      text         COMMENT '摘要',
    `content_json` longtext     COMMENT '正文JSON',
    `change_note`  varchar(500) DEFAULT NULL COMMENT '修改说明',
    `editor_id`    bigint       DEFAULT NULL COMMENT '编辑人',
    `editor_name`  varchar(50)  DEFAULT NULL COMMENT '编辑人姓名',
    `edited_at`    datetime     DEFAULT NULL COMMENT '编辑时间',
    `create_by`    bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`  datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`    bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`  datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`version_id`) USING BTREE,
    KEY `idx_report_version_report` (`report_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='报告版本';

CREATE TABLE `emg_visual_region` (
    `region_id`   bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`      bigint       NOT NULL DEFAULT 0 COMMENT '所属机构，0为全省通用',
    `region_name` varchar(50)  NOT NULL COMMENT '区域名称',
    `road`        varchar(100) DEFAULT NULL COMMENT '所在路段',
    `city_name`   varchar(50)  DEFAULT NULL COMMENT '所在城市',
    `lng`         decimal(10,6) DEFAULT NULL COMMENT '经度',
    `lat`         decimal(10,6) DEFAULT NULL COMMENT '纬度',
    `sort_order`  int          NOT NULL DEFAULT 0 COMMENT '排序',
    `create_by`   bigint       DEFAULT NULL COMMENT '创建者',
    `create_time` datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint       DEFAULT NULL COMMENT '更新者',
    `update_time` datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`region_id`) USING BTREE,
    KEY `idx_visual_region_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='可视化区域坐标';

INSERT INTO `emg_visual_region` (`org_id`, `region_name`, `road`, `city_name`, `lng`, `lat`, `sort_order`)
VALUES
(0, '涿州', '京港澳高速', '保定市', 115.974000, 39.486000, 1),
(0, '保定段', '京港澳高速', '保定市', 115.460000, 38.870000, 2),
(0, '定州', '京港澳高速', '保定市', 114.990000, 38.516000, 3),
(0, '石家庄段', '京港澳高速', '石家庄市', 114.510000, 38.040000, 4),
(0, '邢台段', '京港澳高速', '邢台市', 114.500000, 37.070000, 5),
(0, '邯郸段', '京港澳高速', '邯郸市', 114.490000, 36.610000, 6);

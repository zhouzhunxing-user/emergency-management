-- 6.2.2 应急资源全周期管理：资源总览、机构、人员/队伍、专家、运力、物资、知识文献、资源共享。

-- 物资分类（org_id=0 为全局分类）
CREATE TABLE `emg_resource_category` (
    `category_id`   bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`        bigint       NOT NULL DEFAULT 0 COMMENT '机构ID，0为全局',
    `category_name` varchar(100) NOT NULL COMMENT '分类名称',
    `description`   varchar(500) DEFAULT NULL COMMENT '分类说明',
    `unit_hint`     varchar(50)  DEFAULT NULL COMMENT '常用计量单位',
    `sort_order`    int          NOT NULL DEFAULT 0 COMMENT '排序',
    `status`        int          NOT NULL DEFAULT 1 COMMENT '状态 1启用 0停用',
    `create_by`     bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`   datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`     bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`   datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`       int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`category_id`) USING BTREE,
    KEY `idx_resource_category_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急物资分类';

-- 仓库
CREATE TABLE `emg_resource_warehouse` (
    `warehouse_id`    bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`          bigint       NOT NULL COMMENT '机构ID',
    `warehouse_name`  varchar(150) NOT NULL COMMENT '仓库名称',
    `warehouse_type`  varchar(50)  DEFAULT NULL COMMENT '仓库类型',
    `address`         varchar(300) DEFAULT NULL COMMENT '地址',
    `longitude`       decimal(10,6) DEFAULT NULL COMMENT '经度',
    `latitude`        decimal(10,6) DEFAULT NULL COMMENT '纬度',
    `area`            decimal(12,2) DEFAULT NULL COMMENT '面积（平方米）',
    `used_area`       decimal(12,2) DEFAULT NULL COMMENT '已用面积',
    `temperature_type` varchar(50) DEFAULT NULL COMMENT '温控类型',
    `manager`         varchar(50)  DEFAULT NULL COMMENT '负责人',
    `phone`           varchar(30)  DEFAULT NULL COMMENT '联系电话',
    `iot_status`      varchar(20)  DEFAULT 'UNKNOWN' COMMENT '物联网状态 ONLINE/ALARM/OFFLINE/UNKNOWN',
    `last_sync`       varchar(30)  DEFAULT NULL COMMENT '最后同步时间',
    `status`          int          NOT NULL DEFAULT 1 COMMENT '状态 1启用 0停用',
    `create_by`       bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`     datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`       bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`     datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`         int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`warehouse_id`) USING BTREE,
    KEY `idx_resource_warehouse_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急资源仓库';

-- 物资台账
CREATE TABLE `emg_resource_material` (
    `material_id`   bigint        NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`        bigint        NOT NULL COMMENT '机构ID',
    `category_id`   bigint        NOT NULL COMMENT '分类ID',
    `material_name` varchar(150)  NOT NULL COMMENT '物资名称',
    `spec`          varchar(100)  DEFAULT NULL COMMENT '规格型号',
    `unit`          varchar(30)   NOT NULL COMMENT '计量单位',
    `quantity`      decimal(14,2) NOT NULL DEFAULT 0 COMMENT '库存数量',
    `warn_threshold` decimal(14,2) NOT NULL DEFAULT 0 COMMENT '预警阈值',
    `warehouse_id`  bigint        DEFAULT NULL COMMENT '仓库ID',
    `location`      varchar(200)  DEFAULT NULL COMMENT '库区货位',
    `owner_name`    varchar(50)   DEFAULT NULL COMMENT '负责人',
    `owner_phone`   varchar(30)   DEFAULT NULL COMMENT '联系方式',
    `batch_no`      varchar(80)   DEFAULT NULL COMMENT '最近批次号',
    `data_source`   varchar(30)   DEFAULT 'MANUAL' COMMENT '数据来源 MANUAL/DEMO/IOT',
    `returnable`    int           NOT NULL DEFAULT 0 COMMENT '是否可回收 1是 0否',
    `month_use`     decimal(14,2) NOT NULL DEFAULT 0 COMMENT '本月使用量',
    `status`        int           NOT NULL DEFAULT 1 COMMENT '状态 1启用 0停用',
    `create_by`     bigint        DEFAULT NULL COMMENT '创建者',
    `create_time`   datetime      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`     bigint        DEFAULT NULL COMMENT '更新者',
    `update_time`   datetime      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`       int           NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`material_id`) USING BTREE,
    KEY `idx_resource_material_org` (`org_id`),
    KEY `idx_resource_material_category` (`category_id`),
    KEY `idx_resource_material_warehouse` (`warehouse_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急物资台账';

-- 出入库单
CREATE TABLE `emg_resource_stock_move` (
    `move_id`      bigint        NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`       bigint        NOT NULL COMMENT '机构ID',
    `move_no`      varchar(40)   NOT NULL COMMENT '单据编号',
    `move_type`    varchar(10)   NOT NULL COMMENT '类型 IN入库 OUT出库',
    `material_id`  bigint        NOT NULL COMMENT '物资ID',
    `quantity`     decimal(14,2) NOT NULL COMMENT '数量',
    `batch_no`     varchar(80)   DEFAULT NULL COMMENT '批次号',
    `warehouse_id` bigint        DEFAULT NULL COMMENT '仓库ID',
    `supplier`     varchar(150)  DEFAULT NULL COMMENT '供应商',
    `operator`     varchar(50)   DEFAULT NULL COMMENT '经办人',
    `move_time`    datetime      DEFAULT NULL COMMENT '业务时间',
    `status`       varchar(20)   NOT NULL DEFAULT 'PENDING' COMMENT '状态 PENDING/APPROVED/REJECTED/ACCEPTED',
    `note`         varchar(500)  DEFAULT NULL COMMENT '备注',
    `attachment_name` varchar(200) DEFAULT NULL COMMENT '附件名称',
    `create_by`    bigint        DEFAULT NULL COMMENT '创建者',
    `create_time`  datetime      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`    bigint        DEFAULT NULL COMMENT '更新者',
    `update_time`  datetime      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      int           NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`move_id`) USING BTREE,
    KEY `idx_resource_move_org` (`org_id`),
    KEY `idx_resource_move_material` (`material_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急物资出入库单';

-- 调拨单
CREATE TABLE `emg_resource_transfer` (
    `transfer_id`   bigint        NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`        bigint        NOT NULL COMMENT '机构ID',
    `transfer_no`   varchar(40)   NOT NULL COMMENT '调拨单号',
    `material_id`   bigint        NOT NULL COMMENT '物资ID',
    `quantity`      decimal(14,2) NOT NULL COMMENT '数量',
    `from_location` varchar(200)  DEFAULT NULL COMMENT '调出位置',
    `to_location`   varchar(200)  NOT NULL COMMENT '调入位置',
    `reason`        varchar(500)  DEFAULT NULL COMMENT '调拨原因',
    `priority`      varchar(20)   NOT NULL DEFAULT 'NORMAL' COMMENT '优先级 LOW/NORMAL/HIGH/URGENT',
    `applicant`     varchar(50)   DEFAULT NULL COMMENT '申请人',
    `approver`      varchar(50)   DEFAULT NULL COMMENT '审批人',
    `status`        varchar(20)   NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED/OUTBOUND/SIGNED/RETURNED',
    `plan_time`     datetime      DEFAULT NULL COMMENT '计划送达时间',
    `logistics`     varchar(100)  DEFAULT NULL COMMENT '运输方式',
    `cost`          decimal(12,2) DEFAULT NULL COMMENT '成本',
    `out_time`      datetime      DEFAULT NULL COMMENT '出库时间',
    `sign_time`     datetime      DEFAULT NULL COMMENT '签收时间',
    `return_time`   datetime      DEFAULT NULL COMMENT '归还时间',
    `reject_reason` varchar(500)  DEFAULT NULL COMMENT '驳回原因',
    `create_by`     bigint        DEFAULT NULL COMMENT '创建者',
    `create_time`   datetime      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`     bigint        DEFAULT NULL COMMENT '更新者',
    `update_time`   datetime      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`       int           NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`transfer_id`) USING BTREE,
    KEY `idx_resource_transfer_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急物资调拨单';

-- 盘点单
CREATE TABLE `emg_resource_stock_check` (
    `check_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`       bigint       NOT NULL COMMENT '机构ID',
    `check_no`     varchar(40)  NOT NULL COMMENT '盘点单号',
    `warehouse_id` bigint       NOT NULL COMMENT '仓库ID',
    `check_date`   date         NOT NULL COMMENT '盘点日期',
    `checker`      varchar(50)  DEFAULT NULL COMMENT '盘点人',
    `status`       varchar(20)  NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/CHECKING/DIFF_PENDING/ADJUSTED/REJECTED',
    `approver`     varchar(50)  DEFAULT NULL COMMENT '审批人',
    `approved_at`  datetime     DEFAULT NULL COMMENT '审批时间',
    `note`         varchar(500) DEFAULT NULL COMMENT '备注',
    `create_by`    bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`  datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`    bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`  datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`check_id`) USING BTREE,
    KEY `idx_resource_check_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急物资盘点单';

CREATE TABLE `emg_resource_stock_check_item` (
    `item_id`       bigint        NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `check_id`      bigint        NOT NULL COMMENT '盘点单ID',
    `org_id`        bigint        NOT NULL COMMENT '机构ID',
    `material_id`   bigint        NOT NULL COMMENT '物资ID',
    `material_name` varchar(150)  NOT NULL COMMENT '物资名称快照',
    `book_qty`      decimal(14,2) NOT NULL DEFAULT 0 COMMENT '账面数量',
    `real_qty`      decimal(14,2) NOT NULL DEFAULT 0 COMMENT '实盘数量',
    `diff_qty`      decimal(14,2) NOT NULL DEFAULT 0 COMMENT '差异数量',
    `unit`          varchar(30)   DEFAULT NULL COMMENT '单位',
    `create_by`     bigint        DEFAULT NULL COMMENT '创建者',
    `create_time`   datetime      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`     bigint        DEFAULT NULL COMMENT '更新者',
    `update_time`   datetime      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`       int           NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`item_id`) USING BTREE,
    KEY `idx_resource_check_item_check` (`check_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急物资盘点明细';

-- 应急机构
CREATE TABLE `emg_emergency_org` (
    `emergency_org_id` bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`           bigint       NOT NULL COMMENT '归属机构ID',
    `org_name`         varchar(200) NOT NULL COMMENT '机构名称',
    `org_type`         varchar(50)  NOT NULL COMMENT '机构类型',
    `credit_code`      varchar(50)  DEFAULT NULL COMMENT '统一社会信用代码',
    `address`          varchar(300) DEFAULT NULL COMMENT '详细地址',
    `longitude`        decimal(10,6) DEFAULT NULL COMMENT '经度',
    `latitude`         decimal(10,6) DEFAULT NULL COMMENT '纬度',
    `phone`            varchar(30)  DEFAULT NULL COMMENT '联系电话',
    `leader`           varchar(50)  DEFAULT NULL COMMENT '负责人',
    `leader_title`     varchar(50)  DEFAULT NULL COMMENT '负责人职务',
    `duties`           varchar(500) DEFAULT NULL COMMENT '核心职能',
    `coverage`         varchar(200) DEFAULT NULL COMMENT '覆盖范围',
    `event_types`      varchar(200) DEFAULT NULL COMMENT '事件类型，逗号分隔',
    `staff_count`      int          DEFAULT 0 COMMENT '人员规模',
    `audit_status`     varchar(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
    `audit_remark`     varchar(500) DEFAULT NULL COMMENT '审核意见',
    `data_source`      varchar(30)  DEFAULT 'MANUAL' COMMENT '数据来源 MANUAL/IMPORT/DEMO',
    `create_by`        bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`      datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`        bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`      datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`          int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`emergency_org_id`) USING BTREE,
    KEY `idx_emergency_org_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急机构';

CREATE TABLE `emg_emergency_org_link` (
    `link_id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`           bigint       NOT NULL COMMENT '归属机构ID',
    `from_org_id`      bigint       NOT NULL COMMENT '机构A',
    `to_org_id`        bigint       NOT NULL COMMENT '机构B',
    `link_name`        varchar(150) NOT NULL COMMENT '协同名称',
    `trigger_condition` varchar(300) DEFAULT NULL COMMENT '触发条件',
    `action_desc`      varchar(500) DEFAULT NULL COMMENT '协同动作',
    `enabled`          int          NOT NULL DEFAULT 1 COMMENT '是否启用 1是 0否',
    `create_by`        bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`      datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`        bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`      datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`          int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`link_id`) USING BTREE,
    KEY `idx_emergency_org_link_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急机构协同关系';

-- 救援队伍
CREATE TABLE `emg_rescue_team` (
    `team_id`      bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`       bigint       NOT NULL COMMENT '机构ID',
    `team_name`    varchar(200) NOT NULL COMMENT '队伍名称',
    `team_type`    varchar(50)  NOT NULL COMMENT '队伍类型',
    `people_count` int          NOT NULL DEFAULT 0 COMMENT '队伍规模',
    `leader`       varchar(50)  DEFAULT NULL COMMENT '队长',
    `phone`        varchar(30)  DEFAULT NULL COMMENT '联系电话',
    `location`     varchar(200) DEFAULT NULL COMMENT '驻地',
    `longitude`    decimal(10,6) DEFAULT NULL COMMENT '经度',
    `latitude`     decimal(10,6) DEFAULT NULL COMMENT '纬度',
    `event_types`  varchar(200) DEFAULT NULL COMMENT '处置事件类型',
    `equipment`    varchar(500) DEFAULT NULL COMMENT '主要装备',
    `expert_names` varchar(200) DEFAULT NULL COMMENT '专家名单',
    `tech_level`   varchar(20)  DEFAULT NULL COMMENT '技术水平',
    `team_status`  varchar(20)  DEFAULT 'ON_DUTY' COMMENT 'ON_DUTY在岗/STANDBY备勤/TRAINING培训',
    `audit_status` varchar(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
    `create_by`    bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`  datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`    bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`  datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`team_id`) USING BTREE,
    KEY `idx_rescue_team_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急救援队伍';

-- 应急人员
CREATE TABLE `emg_rescue_staff` (
    `staff_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`       bigint       NOT NULL COMMENT '机构ID',
    `team_id`      bigint       DEFAULT NULL COMMENT '队伍ID',
    `staff_name`   varchar(50)  NOT NULL COMMENT '姓名',
    `id_card`      varchar(30)  DEFAULT NULL COMMENT '身份证号',
    `gender`       varchar(10)  DEFAULT NULL COMMENT '性别',
    `birth_month`  varchar(10)  DEFAULT NULL COMMENT '出生年月 yyyy-MM',
    `phone`        varchar(30)  DEFAULT NULL COMMENT '联系电话',
    `post`         varchar(50)  DEFAULT NULL COMMENT '岗位',
    `staff_status` varchar(20)  DEFAULT 'ON_DUTY' COMMENT 'ON_DUTY在岗/STANDBY备勤/LEAVE休假/TRAINING培训',
    `data_source`  varchar(30)  DEFAULT 'MANUAL' COMMENT '数据来源',
    `audit_status` varchar(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
    `create_by`    bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`  datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`    bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`  datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`staff_id`) USING BTREE,
    KEY `idx_rescue_staff_org` (`org_id`),
    KEY `idx_rescue_staff_team` (`team_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急救援人员';

CREATE TABLE `emg_staff_cert` (
    `cert_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`      bigint       NOT NULL COMMENT '机构ID',
    `staff_id`    bigint       NOT NULL COMMENT '人员ID',
    `cert_name`   varchar(150) NOT NULL COMMENT '资质名称',
    `cert_no`     varchar(80)  DEFAULT NULL COMMENT '证书编号',
    `issued_date` date         DEFAULT NULL COMMENT '发证日期',
    `expire_date` date         DEFAULT NULL COMMENT '有效期至',
    `issuer`      varchar(150) DEFAULT NULL COMMENT '发证机构',
    `create_by`   bigint       DEFAULT NULL COMMENT '创建者',
    `create_time` datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint       DEFAULT NULL COMMENT '更新者',
    `update_time` datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`cert_id`) USING BTREE,
    KEY `idx_staff_cert_staff` (`staff_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='人员资质证书';

-- 人员任务
CREATE TABLE `emg_rescue_task` (
    `task_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`      bigint       NOT NULL COMMENT '机构ID',
    `event_type`  varchar(50)  NOT NULL COMMENT '事件类型',
    `title`       varchar(200) NOT NULL COMMENT '任务标题',
    `staff_id`    bigint       DEFAULT NULL COMMENT '人员ID',
    `team_id`     bigint       DEFAULT NULL COMMENT '队伍ID',
    `post`        varchar(50)  DEFAULT NULL COMMENT '岗位',
    `task_status` varchar(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/ACCEPTED/COMPLETED',
    `source`      varchar(30)  DEFAULT 'MATCH' COMMENT '来源 MATCH/MANUAL',
    `create_by`   bigint       DEFAULT NULL COMMENT '创建者',
    `create_time` datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint       DEFAULT NULL COMMENT '更新者',
    `update_time` datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`task_id`) USING BTREE,
    KEY `idx_rescue_task_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急人员任务';

-- 专家库
CREATE TABLE `emg_expert` (
    `expert_id`    bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`       bigint       NOT NULL COMMENT '机构ID',
    `expert_name`  varchar(50)  NOT NULL COMMENT '专家姓名',
    `unit`         varchar(150) DEFAULT NULL COMMENT '所属单位',
    `birth_month`  varchar(10)  DEFAULT NULL COMMENT '出生年月',
    `gender`       varchar(10)  DEFAULT NULL COMMENT '性别',
    `title`        varchar(50)  DEFAULT NULL COMMENT '职称',
    `post`         varchar(50)  DEFAULT NULL COMMENT '职务',
    `phone`        varchar(30)  DEFAULT NULL COMMENT '联系电话',
    `address`      varchar(200) DEFAULT NULL COMMENT '家庭住址',
    `field`        varchar(100) DEFAULT NULL COMMENT '专业领域',
    `specialties`  varchar(300) DEFAULT NULL COMMENT '专业特长',
    `audit_status` varchar(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
    `data_source`  varchar(30)  DEFAULT 'MANUAL' COMMENT '数据来源',
    `create_by`    bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`  datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`    bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`  datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`expert_id`) USING BTREE,
    KEY `idx_expert_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急专家库';

-- 运输企业
CREATE TABLE `emg_transport_company` (
    `company_id`    bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`        bigint       NOT NULL COMMENT '机构ID',
    `company_name`  varchar(200) NOT NULL COMMENT '企业名称',
    `credit_code`   varchar(50)  DEFAULT NULL COMMENT '统一社会信用代码',
    `contact`       varchar(50)  DEFAULT NULL COMMENT '联系人',
    `phone`         varchar(30)  DEFAULT NULL COMMENT '联系电话',
    `address`       varchar(300) DEFAULT NULL COMMENT '地址',
    `longitude`     decimal(10,6) DEFAULT NULL COMMENT '经度',
    `latitude`      decimal(10,6) DEFAULT NULL COMMENT '纬度',
    `vehicle_count` int          DEFAULT 0 COMMENT '车辆数',
    `driver_count`  int          DEFAULT 0 COMMENT '驾驶员数',
    `audit_status`  varchar(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
    `audit_note`    varchar(500) DEFAULT NULL COMMENT '审核意见',
    `create_by`     bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`   datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`     bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`   datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`       int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`company_id`) USING BTREE,
    KEY `idx_transport_company_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急运输企业';

-- 车辆
CREATE TABLE `emg_transport_vehicle` (
    `vehicle_id`       bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`           bigint       NOT NULL COMMENT '机构ID',
    `plate`            varchar(30)  NOT NULL COMMENT '车牌号',
    `vehicle_type`     varchar(80)  NOT NULL COMMENT '车辆类型',
    `capacity`         varchar(50)  DEFAULT NULL COMMENT '载重/能力',
    `company_id`       bigint       DEFAULT NULL COMMENT '所属企业',
    `driver`           varchar(50)  DEFAULT NULL COMMENT '驾驶员',
    `vehicle_status`   varchar(20)  DEFAULT 'AVAILABLE' COMMENT 'AVAILABLE/IN_USE/REPAIR/DISABLED',
    `audit_status`     varchar(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
    `location`         varchar(200) DEFAULT NULL COMMENT '当前位置',
    `longitude`        decimal(10,6) DEFAULT NULL COMMENT '经度',
    `latitude`         decimal(10,6) DEFAULT NULL COMMENT '纬度',
    `mileage`          decimal(12,2) DEFAULT NULL COMMENT '里程',
    `insurance_expire` date         DEFAULT NULL COMMENT '保险到期',
    `inspection_expire` date        DEFAULT NULL COMMENT '年检到期',
    `create_by`        bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`      datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`        bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`      datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`          int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`vehicle_id`) USING BTREE,
    KEY `idx_transport_vehicle_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急运输车辆';

-- 驾驶员
CREATE TABLE `emg_transport_driver` (
    `driver_id`     bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`        bigint       NOT NULL COMMENT '机构ID',
    `driver_name`   varchar(50)  NOT NULL COMMENT '姓名',
    `company_id`    bigint       DEFAULT NULL COMMENT '所属企业',
    `phone`         varchar(30)  DEFAULT NULL COMMENT '联系电话',
    `license_type`  varchar(10)  DEFAULT NULL COMMENT '准驾车型',
    `license_no`    varchar(50)  DEFAULT NULL COMMENT '驾驶证号',
    `license_expire` date        DEFAULT NULL COMMENT '驾驶证有效期',
    `driver_status` varchar(20)  DEFAULT 'ON_DUTY' COMMENT 'ON_DUTY/STANDBY/LEAVE',
    `audit_status`  varchar(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
    `trips`         int          DEFAULT 0 COMMENT '出勤次数',
    `create_by`     bigint       DEFAULT NULL COMMENT '创建者',
    `create_time`   datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`     bigint       DEFAULT NULL COMMENT '更新者',
    `update_time`   datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`       int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`driver_id`) USING BTREE,
    KEY `idx_transport_driver_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急运输驾驶员';

-- 知识文献
CREATE TABLE `emg_knowledge_doc` (
    `doc_id`      bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`      bigint       NOT NULL COMMENT '机构ID',
    `title`       varchar(250) NOT NULL COMMENT '文献标题',
    `category`    varchar(50)  NOT NULL COMMENT '分类',
    `tags`        varchar(200) DEFAULT NULL COMMENT '标签',
    `version`     varchar(20)  DEFAULT 'V1.0' COMMENT '当前版本',
    `owner_name`  varchar(50)  DEFAULT NULL COMMENT '上传人',
    `doc_status`  varchar(20)  NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PENDING/PUBLISHED/REJECTED',
    `shared`      int          NOT NULL DEFAULT 0 COMMENT '是否共享 1是 0否',
    `summary`     varchar(500) DEFAULT NULL COMMENT '摘要',
    `content`     longtext     COMMENT '正文',
    `data_source` varchar(30)  DEFAULT 'MANUAL' COMMENT '数据来源 MANUAL/IMPORT/PLATFORM',
    `downloads`   int          NOT NULL DEFAULT 0 COMMENT '下载次数',
    `reviewer`    varchar(50)  DEFAULT NULL COMMENT '审核人',
    `review_note` varchar(500) DEFAULT NULL COMMENT '审核意见',
    `publish_time` datetime    DEFAULT NULL COMMENT '发布时间',
    `create_by`   bigint       DEFAULT NULL COMMENT '创建者',
    `create_time` datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint       DEFAULT NULL COMMENT '更新者',
    `update_time` datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`doc_id`) USING BTREE,
    KEY `idx_knowledge_doc_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急知识文献';

CREATE TABLE `emg_knowledge_version` (
    `version_id`  bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `doc_id`      bigint       NOT NULL COMMENT '文献ID',
    `org_id`      bigint       NOT NULL COMMENT '机构ID',
    `version`     varchar(20)  NOT NULL COMMENT '版本号',
    `change_note` varchar(500) DEFAULT NULL COMMENT '变更说明',
    `operator`    varchar(50)  DEFAULT NULL COMMENT '操作人',
    `version_status` varchar(20) DEFAULT NULL COMMENT '当时状态',
    `create_by`   bigint       DEFAULT NULL COMMENT '创建者',
    `create_time` datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint       DEFAULT NULL COMMENT '更新者',
    `update_time` datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`version_id`) USING BTREE,
    KEY `idx_knowledge_version_doc` (`doc_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='知识文献版本';

-- 共享规则与记录
CREATE TABLE `emg_resource_share_rule` (
    `rule_id`    bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`     bigint       NOT NULL COMMENT '机构ID',
    `rule_name`  varchar(150) NOT NULL COMMENT '规则名称',
    `target`     varchar(200) DEFAULT NULL COMMENT '共享对象',
    `categories` varchar(200) DEFAULT NULL COMMENT '共享分类',
    `share_mode` varchar(30)  DEFAULT 'MANUAL' COMMENT 'AUTO/MANUAL/AGREEMENT',
    `enabled`    int          NOT NULL DEFAULT 1 COMMENT '是否启用 1是 0否',
    `note`       varchar(500) DEFAULT NULL COMMENT '说明',
    `create_by`  bigint       DEFAULT NULL COMMENT '创建者',
    `create_time` datetime    DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`  bigint       DEFAULT NULL COMMENT '更新者',
    `update_time` datetime    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`    int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`rule_id`) USING BTREE,
    KEY `idx_resource_share_rule_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急资源共享规则';

CREATE TABLE `emg_resource_share_record` (
    `record_id`   bigint       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `org_id`      bigint       NOT NULL COMMENT '机构ID',
    `target`      varchar(200) NOT NULL COMMENT '接收方',
    `channel`     varchar(50)  DEFAULT NULL COMMENT '渠道',
    `share_mode`  varchar(30)  DEFAULT NULL COMMENT '共享方式',
    `scope`       varchar(1000) DEFAULT NULL COMMENT '共享内容',
    `format`      varchar(20)  DEFAULT 'CSV' COMMENT '导出格式',
    `share_time`  datetime     DEFAULT NULL COMMENT '共享时间',
    `record_status` varchar(20) DEFAULT 'SENT' COMMENT 'SENT/PENDING/RECEIVED/FAILED',
    `operator`    varchar(50)  DEFAULT NULL COMMENT '操作人',
    `ack_time`    datetime     DEFAULT NULL COMMENT '确认时间',
    `create_by`   bigint       DEFAULT NULL COMMENT '创建者',
    `create_time` datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_by`   bigint       DEFAULT NULL COMMENT '更新者',
    `update_time` datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     int          NOT NULL DEFAULT 0 COMMENT '是否删除 0否 1是',
    PRIMARY KEY (`record_id`) USING BTREE,
    KEY `idx_resource_share_record_org` (`org_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急资源共享记录';

-- 菜单
INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`)
VALUES (7300, 20, 1, '资源总览', 'M', '/resource/overview', 'resource/ResourceOverviewView', 'resource:overview:view', 'DataBoard', 1, 1),
       (7310, 20, 2, '资源台账', 'M', '/resource/ledger', 'resource/ResourceLedgerView', 'resource:ledger:view', 'OfficeBuilding', 1, 1),
       (7320, 20, 3, '物资装备', 'M', '/resource/materials', 'resource/ResourceMaterialsView', 'resource:material:list', 'Box', 1, 1),
       (7330, 20, 4, '知识文献', 'M', '/resource/knowledge', 'resource/ResourceKnowledgeView', 'resource:knowledge:list', 'Reading', 1, 1);

INSERT INTO `sys_menu` (`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `perms`, `visible`, `status`) VALUES
(7301, 7300, 1, '导出资源', 'B', 'resource:overview:export', 1, 1),
(7311, 7310, 1, '新增应急机构', 'B', 'resource:org:create', 1, 1),
(7312, 7310, 2, '编辑应急机构', 'B', 'resource:org:edit', 1, 1),
(7313, 7310, 3, '删除应急机构', 'B', 'resource:org:delete', 1, 1),
(7314, 7310, 4, '审核应急机构', 'B', 'resource:org:audit', 1, 1),
(7315, 7310, 5, '导出应急机构', 'B', 'resource:org:export', 1, 1),
(7316, 7310, 6, '导入应急机构', 'B', 'resource:org:import', 1, 1),
(7317, 7310, 7, '维护协同关系', 'B', 'resource:org:link', 1, 1),
(7321, 7310, 8, '新增队伍', 'B', 'resource:team:create', 1, 1),
(7322, 7310, 9, '编辑队伍', 'B', 'resource:team:edit', 1, 1),
(7323, 7310, 10, '审核队伍', 'B', 'resource:team:audit', 1, 1),
(7324, 7310, 11, '新增人员', 'B', 'resource:staff:create', 1, 1),
(7325, 7310, 12, '编辑人员', 'B', 'resource:staff:edit', 1, 1),
(7326, 7310, 13, '审核人员', 'B', 'resource:staff:audit', 1, 1),
(7327, 7310, 14, '维护资质', 'B', 'resource:staff:cert', 1, 1),
(7328, 7310, 15, '派发人员任务', 'B', 'resource:staff:task', 1, 1),
(7331, 7310, 16, '新增专家', 'B', 'resource:expert:create', 1, 1),
(7332, 7310, 17, '编辑专家', 'B', 'resource:expert:edit', 1, 1),
(7333, 7310, 18, '删除专家', 'B', 'resource:expert:delete', 1, 1),
(7334, 7310, 19, '审核专家', 'B', 'resource:expert:audit', 1, 1),
(7335, 7310, 20, '专家通讯录导出', 'B', 'resource:expert:export', 1, 1),
(7341, 7310, 21, '新增运力', 'B', 'resource:transport:create', 1, 1),
(7342, 7310, 22, '编辑运力', 'B', 'resource:transport:edit', 1, 1),
(7343, 7310, 23, '审核运力', 'B', 'resource:transport:audit', 1, 1),
(7351, 7320, 1, '维护物资分类', 'B', 'resource:category:edit', 1, 1),
(7352, 7320, 2, '维护仓库', 'B', 'resource:warehouse:edit', 1, 1),
(7353, 7320, 3, '新增物资', 'B', 'resource:material:create', 1, 1),
(7354, 7320, 4, '编辑物资', 'B', 'resource:material:edit', 1, 1),
(7355, 7320, 5, '删除物资', 'B', 'resource:material:delete', 1, 1),
(7356, 7320, 6, '导出物资', 'B', 'resource:material:export', 1, 1),
(7357, 7320, 7, '物资入库', 'B', 'resource:stock:in', 1, 1),
(7358, 7320, 8, '物资出库', 'B', 'resource:stock:out', 1, 1),
(7359, 7320, 9, '出入库审批', 'B', 'resource:stock:approve', 1, 1),
(7360, 7320, 10, '发起调拨', 'B', 'resource:transfer:create', 1, 1),
(7361, 7320, 11, '调拨审批', 'B', 'resource:transfer:approve', 1, 1),
(7362, 7320, 12, '调拨出库', 'B', 'resource:transfer:outbound', 1, 1),
(7363, 7320, 13, '调拨签收', 'B', 'resource:transfer:sign', 1, 1),
(7364, 7320, 14, '调拨归还', 'B', 'resource:transfer:return', 1, 1),
(7365, 7320, 15, '新建盘点', 'B', 'resource:check:create', 1, 1),
(7366, 7320, 16, '盘点调整审批', 'B', 'resource:check:approve', 1, 1),
(7371, 7330, 1, '新建文献', 'B', 'resource:knowledge:create', 1, 1),
(7372, 7330, 2, '编辑文献', 'B', 'resource:knowledge:edit', 1, 1),
(7373, 7330, 3, '删除文献', 'B', 'resource:knowledge:delete', 1, 1),
(7374, 7330, 4, '审核文献', 'B', 'resource:knowledge:review', 1, 1),
(7375, 7330, 5, '资源导出共享', 'B', 'resource:share:export', 1, 1),
(7376, 7330, 6, '维护共享规则', 'B', 'resource:share:rule', 1, 1);

-- 角色授权：管理员全部，值班长审批与共享，值班员查看与申请
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id FROM `sys_role` r JOIN `sys_menu` m
WHERE r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN')
  AND (m.menu_id IN (20, 7300, 7310, 7320, 7330) OR m.menu_id BETWEEN 7301 AND 7399)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id FROM `sys_role` r JOIN `sys_menu` m
WHERE r.role_code = 'DUTY_LEADER'
  AND m.menu_id IN (20, 7300, 7310, 7320, 7330, 7301,
      7359, 7361, 7363, 7364, 7366, 7375)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.role_id, m.menu_id FROM `sys_role` r JOIN `sys_menu` m
WHERE r.role_code = 'DUTY_OPERATOR'
  AND m.menu_id IN (20, 7300, 7310, 7320, 7330, 7360, 7357, 7358)
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id);

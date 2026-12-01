CREATE TABLE emg_duty_contact (
    contact_id bigint NOT NULL AUTO_INCREMENT COMMENT '联系人ID',
    org_id bigint NOT NULL COMMENT '机构ID',
    owner_id bigint NOT NULL COMMENT '联系人所有者账号ID',
    display_name varchar(80) NOT NULL COMMENT '姓名',
    phone varchar(32) NOT NULL COMMENT '规范化联系号码',
    category varchar(40) NOT NULL DEFAULT '未分组' COMMENT '分组',
    remark varchar(500) NOT NULL DEFAULT '' COMMENT '备注',
    data_source varchar(16) NOT NULL DEFAULT 'MANUAL' COMMENT 'MANUAL手工 / DEMO初始化',
    source_key varchar(100) NULL COMMENT '同来源的稳定外部标识',
    version int NOT NULL DEFAULT 0 COMMENT '并发修改版本',
    create_by bigint NULL COMMENT '创建者',
    create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by bigint NULL COMMENT '更新者',
    update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (contact_id),
    UNIQUE KEY uk_duty_contact_phone (org_id, owner_id, phone),
    UNIQUE KEY uk_duty_contact_source (org_id, owner_id, data_source, source_key),
    KEY idx_duty_contact_category (org_id, owner_id, category, contact_id),
    KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='按账号及机构隔离的私人值守联系人';

INSERT INTO sys_menu
(menu_id, parent_id, sort_order, menu_name, menu_type, route, component, perms, icon, visible, status, is_cache)
VALUES (2213, 22, 4, '查询通讯录', 'F', NULL, NULL, 'emg:duty:directory:list', NULL, 0, 1, 0),
       (2214, 22, 5, '管理个人联系人', 'F', NULL, NULL, 'emg:duty:directory:edit', NULL, 0, 1, 0),
       (2215, 22, 6, '导出个人通讯录', 'F', NULL, NULL, 'emg:duty:directory:export', NULL, 0, 1, 0);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT rm.role_id, m.menu_id
FROM sys_role_menu rm JOIN sys_menu m ON m.menu_id IN (2213, 2214, 2215)
JOIN sys_role r ON r.role_id = rm.role_id
WHERE rm.menu_id = 22 AND r.deleted = 0 AND r.status = 1
  AND r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER', 'DUTY_OPERATOR');

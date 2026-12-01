CREATE TABLE emg_duty_complaint (
    complaint_id BIGINT NOT NULL AUTO_INCREMENT,
    complaint_no VARCHAR(32) NOT NULL,
    org_id BIGINT NOT NULL,
    call_id BIGINT NOT NULL,
    record_id BIGINT NOT NULL,
    source_order_no VARCHAR(100) DEFAULT NULL,
    complaint_time DATETIME NOT NULL,
    title VARCHAR(120) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ACCEPTED',
    assignee_id BIGINT DEFAULT NULL,
    assignee_name VARCHAR(100) DEFAULT NULL,
    resolution VARCHAR(1000) DEFAULT NULL,
    public_feedback VARCHAR(500) DEFAULT NULL,
    lookup_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL,
    version INT NOT NULL DEFAULT 0,
    create_by BIGINT DEFAULT NULL,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_by BIGINT DEFAULT NULL,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (complaint_id),
    UNIQUE KEY uk_complaint_no (complaint_no),
    UNIQUE KEY uk_complaint_call (call_id),
    UNIQUE KEY uk_complaint_order (org_id, source_order_no),
    UNIQUE KEY uk_complaint_lookup (lookup_hash),
    KEY idx_complaint_org_status (org_id, status, complaint_time, complaint_id),
    KEY idx_complaint_org_time (org_id, complaint_time, complaint_id),
    KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守投诉工单';

CREATE TABLE emg_duty_complaint_log (
    log_id BIGINT NOT NULL AUTO_INCREMENT,
    org_id BIGINT NOT NULL,
    complaint_id BIGINT NOT NULL,
    action VARCHAR(20) NOT NULL,
    actor_name VARCHAR(100) NOT NULL,
    assignee_name VARCHAR(100) DEFAULT NULL,
    remark VARCHAR(1000) DEFAULT NULL,
    create_by BIGINT DEFAULT NULL,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_by BIGINT DEFAULT NULL,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (log_id),
    KEY idx_complaint_log (org_id, complaint_id, log_id),
    KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='投诉工单处理流水';

INSERT INTO sys_menu
(menu_id, parent_id, sort_order, menu_name, menu_type, route, component, perms, icon, visible, status, is_cache)
VALUES (2211, 22, 2, '分派投诉工单', 'F', NULL, NULL, 'emg:duty:complaint:dispatch', NULL, 0, 1, 0),
       (2212, 22, 3, '办理投诉工单', 'F', NULL, NULL, 'emg:duty:complaint:work', NULL, 0, 1, 0);
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, 2211 FROM sys_role r JOIN sys_role_menu rm ON rm.role_id = r.role_id AND rm.menu_id = 22
WHERE r.deleted = 0 AND r.status = 1 AND r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER');
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, 2212 FROM sys_role r JOIN sys_role_menu rm ON rm.role_id = r.role_id AND rm.menu_id = 22
WHERE r.deleted = 0 AND r.status = 1 AND r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER', 'DUTY_OPERATOR');

CREATE TABLE emg_duty_attendance_application (
    application_id BIGINT NOT NULL AUTO_INCREMENT,
    org_id BIGINT NOT NULL,
    applicant_id BIGINT NOT NULL,
    application_type VARCHAR(16) NOT NULL,
    attendance_id BIGINT DEFAULT NULL,
    start_time DATETIME DEFAULT NULL,
    end_time DATETIME DEFAULT NULL,
    reason VARCHAR(1000) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    reviewer_id BIGINT DEFAULT NULL,
    review_remark VARCHAR(1000) DEFAULT NULL,
    reviewed_at DATETIME DEFAULT NULL,
    withdrawn_at DATETIME DEFAULT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (application_id),
    KEY idx_application_org_status (org_id, status, application_id),
    KEY idx_application_applicant (org_id, applicant_id, application_id),
    KEY idx_application_attendance (attendance_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

INSERT INTO sys_menu
(menu_id, parent_id, sort_order, menu_name, menu_type, route, component, perms, icon, visible, status, is_cache)
VALUES (1802, 18, 3, '提交考勤申请', 'F', NULL, NULL, 'emg:duty:attendance:apply', NULL, 0, 1, 0),
       (1803, 18, 4, '审批考勤申请', 'F', NULL, NULL, 'emg:duty:attendance:approve', NULL, 0, 1, 0),
       (1804, 18, 5, '查看全局同步批次', 'F', NULL, NULL, 'emg:duty:attendance:sync-log', NULL, 0, 1, 0);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id FROM sys_role r JOIN sys_menu m ON (
    (m.menu_id = 18 AND r.role_code = 'DUTY_OPERATOR') OR
    (m.menu_id = 1802 AND r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER', 'DUTY_OPERATOR')) OR
    (m.menu_id = 1803 AND r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER')) OR
    (m.menu_id = 1804 AND r.role_code = 'SYS_ADMIN')
) WHERE r.deleted = 0 AND r.status = 1 AND NOT EXISTS (
    SELECT 1 FROM sys_role_menu rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id
);

-- 业务表：值守岗位分类、临时／外协人员及打卡设备台账。
CREATE TABLE emg_duty_person_assignment (
    org_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    job_type VARCHAR(16) NOT NULL,
    PRIMARY KEY (org_id, user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE emg_duty_temporary_person (
    person_id BIGINT NOT NULL AUTO_INCREMENT,
    org_id BIGINT NOT NULL,
    personnel_no VARCHAR(100) NOT NULL,
    person_name VARCHAR(64) NOT NULL,
    person_type VARCHAR(16) NOT NULL,
    dept_id BIGINT NOT NULL,
    job_type VARCHAR(16) NOT NULL,
    enabled TINYINT NOT NULL DEFAULT 1,
    create_by BIGINT DEFAULT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by BIGINT DEFAULT NULL,
    update_time DATETIME DEFAULT NULL,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (person_id),
    UNIQUE KEY uk_duty_temporary_person_no (org_id, personnel_no),
    KEY idx_duty_temporary_person_dept (org_id, dept_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE emg_duty_attendance_device (
    device_id BIGINT NOT NULL AUTO_INCREMENT,
    org_id BIGINT NOT NULL,
    device_no VARCHAR(64) NOT NULL,
    device_type VARCHAR(16) NOT NULL,
    location_type VARCHAR(16) NOT NULL,
    location VARCHAR(200) NOT NULL,
    dept_id BIGINT NOT NULL,
    job_type VARCHAR(16) NOT NULL,
    enabled_on DATE NOT NULL,
    owner_id BIGINT NOT NULL,
    enabled TINYINT NOT NULL DEFAULT 1,
    create_by BIGINT DEFAULT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_by BIGINT DEFAULT NULL,
    update_time DATETIME DEFAULT NULL,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (device_id),
    UNIQUE KEY uk_duty_device_no (org_id, device_no),
    KEY idx_duty_device_dept (org_id, dept_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- 复用考勤管理路由，只增加权限节点，不增加侧栏菜单。
INSERT INTO sys_menu
(menu_id, parent_id, sort_order, menu_name, menu_type, route, component, perms, icon, visible, status, is_cache)
VALUES (1805, 18, 6, '查看人员与设备台账', 'F', NULL, NULL, 'emg:duty:attendance:registry:list', NULL, 0, 1, 0),
       (1806, 18, 7, '维护人员与设备台账', 'F', NULL, NULL, 'emg:duty:attendance:registry:edit', NULL, 0, 1, 0),
       (1807, 18, 8, '导出设备台账', 'F', NULL, NULL, 'emg:duty:attendance:registry:export', NULL, 0, 1, 0);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id FROM sys_role r JOIN sys_menu m ON m.menu_id IN (1805, 1806, 1807)
WHERE r.deleted = 0 AND r.status = 1 AND r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER')
AND EXISTS (SELECT 1 FROM sys_role_menu rm WHERE rm.role_id = r.role_id AND rm.menu_id = 18);

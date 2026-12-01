CREATE TABLE emg_duty_patrol_camera (
    camera_id BIGINT NOT NULL AUTO_INCREMENT COMMENT '巡查摄像机ID',
    org_id BIGINT NOT NULL COMMENT '所属机构',
    camera_code VARCHAR(64) NOT NULL COMMENT '机构内唯一编号',
    camera_name VARCHAR(120) NOT NULL COMMENT '摄像机名称',
    point_name VARCHAR(200) NOT NULL COMMENT '点位',
    video_source VARCHAR(16) NOT NULL COMMENT 'DEMO 本地样片，EXTERNAL 正式接入',
    playback_path VARCHAR(500) DEFAULT NULL COMMENT '浏览器可播放地址或站内资源路径',
    connection_status VARCHAR(16) NOT NULL DEFAULT 'UNKNOWN' COMMENT 'ONLINE/OFFLINE/UNKNOWN',
    create_by BIGINT DEFAULT NULL COMMENT '创建人',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by BIGINT DEFAULT NULL COMMENT '更新人',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted INT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (camera_id),
    UNIQUE KEY uk_duty_patrol_camera_code (org_id, camera_code),
    KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='值守视频巡查点位目录';

ALTER TABLE emg_duty_patrol_task ADD COLUMN playback_path VARCHAR(500) DEFAULT NULL COMMENT '任务取证播放来源快照';

CREATE TABLE emg_duty_patrol_review_log (
    log_id BIGINT NOT NULL AUTO_INCREMENT COMMENT '审批流水ID',
    task_id BIGINT NOT NULL COMMENT '巡查任务ID',
    org_id BIGINT NOT NULL COMMENT '所属机构',
    action VARCHAR(16) NOT NULL COMMENT 'SUBMIT/APPROVED/RETURNED',
    actor_name VARCHAR(100) NOT NULL COMMENT '操作人姓名快照',
    remark VARCHAR(500) DEFAULT NULL COMMENT '审批意见或重提说明',
    create_by BIGINT DEFAULT NULL COMMENT '操作人',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间',
    update_by BIGINT DEFAULT NULL COMMENT '更新人',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted INT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (log_id),
    KEY idx_patrol_review_task (org_id, task_id, log_id),
    KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='巡查本地审批历史';

INSERT INTO sys_menu
(menu_id, parent_id, sort_order, menu_name, menu_type, route, component, perms, icon, visible, status, is_cache)
VALUES (2303, 23, 4, '审批巡查任务', 'F', NULL, NULL, 'emg:duty:patrol:review', NULL, 0, 1, 0);
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, 2303 FROM sys_role r JOIN sys_role_menu rm ON rm.role_id = r.role_id AND rm.menu_id = 23
WHERE r.deleted = 0 AND r.status = 1 AND r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER');

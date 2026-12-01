-- Keep signed records and distinguish legacy password confirmations from genuine identity integrations.
ALTER TABLE emg_duty_handover
    ADD COLUMN due_at datetime NULL COMMENT '本轮审核或接班确认截止（北京时间）',
    ADD COLUMN confirmation_method varchar(24) NULL COMMENT 'PASSWORD 或 LEGACY_PASSWORD',
    MODIFY COLUMN face_verified tinyint NOT NULL DEFAULT 0 COMMENT '可信人脸核验结果；当前未接入',
    ADD KEY idx_handover_incoming_todo (org_id, incoming_leader_id, handover_status, due_at),
    ADD KEY idx_handover_outgoing_todo (org_id, outgoing_leader_id, handover_status, due_at);

UPDATE emg_duty_handover SET confirmation_method = 'LEGACY_PASSWORD', face_verified = 0
WHERE handover_status = 'CONFIRMED';
-- Pending self-signatures from the old form must pass through a reviewer to be returned.
UPDATE emg_duty_handover SET handover_status = 'REVIEW'
WHERE deleted = 0 AND handover_status = 'PENDING' AND outgoing_leader_id = incoming_leader_id;

CREATE TABLE emg_duty_handover_event (
    event_id bigint NOT NULL AUTO_INCREMENT,
    handover_id bigint NOT NULL,
    action varchar(24) NOT NULL,
    actor_id bigint NOT NULL,
    actor_name varchar(50) NULL,
    opinion varchar(500) NULL,
    occurred_at datetime NOT NULL,
    PRIMARY KEY (event_id),
    KEY idx_handover_event_order (handover_id, event_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='交接单办理历史';

INSERT INTO sys_menu
(menu_id, parent_id, sort_order, menu_name, menu_type, route, component, perms, icon, visible, status, is_cache)
VALUES (2405, 24, 6, '审核交接', 'F', NULL, NULL, 'emg:duty:handover:review', NULL, 0, 1, 0);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT role_id, 2405 FROM sys_role
WHERE deleted = 0 AND status = 1 AND role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN');

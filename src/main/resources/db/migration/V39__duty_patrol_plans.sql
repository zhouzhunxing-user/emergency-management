-- 巡查标准与周期计划共用配置，一条规则形成独立的任务快照。
CREATE TABLE emg_duty_patrol_plan (
    plan_id BIGINT NOT NULL AUTO_INCREMENT COMMENT '巡查计划ID',
    org_id BIGINT NOT NULL COMMENT '所属机构',
    plan_name VARCHAR(100) NOT NULL COMMENT '计划名称',
    point_name VARCHAR(200) NOT NULL COMMENT '巡查点位',
    checklist VARCHAR(2000) NOT NULL COMMENT '检查标准，每行一项',
    owner_id BIGINT NOT NULL COMMENT '默认执行人',
    frequency VARCHAR(12) NOT NULL COMMENT 'DAILY 或 WEEKLY',
    weekday TINYINT NOT NULL DEFAULT 0 COMMENT '每日为0，每周为1（周一）至7（周日）',
    plan_at TIME NOT NULL COMMENT '北京时间计划时刻',
    starts_on DATE NOT NULL COMMENT '首次生效日期',
    enabled TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
    create_by BIGINT DEFAULT NULL COMMENT '创建者',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by BIGINT DEFAULT NULL COMMENT '更新者',
    update_time DATETIME DEFAULT NULL COMMENT '更新时间',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (plan_id),
    KEY idx_patrol_plan_org (org_id, plan_id),
    KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='巡查标准与周期计划';

ALTER TABLE emg_duty_patrol_task
    ADD COLUMN plan_id BIGINT DEFAULT NULL COMMENT '来源周期计划ID',
    ADD COLUMN occurrence_date DATE DEFAULT NULL COMMENT '周期任务归属日期',
    ADD COLUMN plan_name VARCHAR(100) DEFAULT NULL COMMENT '计划名称快照',
    ADD COLUMN checklist VARCHAR(2000) DEFAULT NULL COMMENT '检查标准快照',
    ADD COLUMN execution_note VARCHAR(1000) DEFAULT NULL COMMENT '正常巡查结果备注',
    ADD COLUMN executed_at DATETIME DEFAULT NULL COMMENT '巡查结果提交时间',
    ADD COLUMN executed_by BIGINT DEFAULT NULL COMMENT '巡查结果提交人',
    ADD COLUMN executor_name VARCHAR(50) DEFAULT NULL COMMENT '提交人姓名快照',
    ADD UNIQUE KEY uk_patrol_plan_day (plan_id, occurrence_date);

INSERT INTO sys_menu
(menu_id, parent_id, sort_order, menu_name, menu_type, route, component, perms, icon, visible, status, is_cache)
VALUES (7010, 70, 11, '维护巡查标准与周期', 'F', NULL, NULL, 'emg:config:duty:patrol:edit', NULL, 0, 1, 0);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, 7010 FROM sys_role r
JOIN sys_role_menu rm ON rm.role_id = r.role_id AND rm.menu_id = 70
WHERE r.deleted = 0 AND r.status = 1 AND r.role_code IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER');

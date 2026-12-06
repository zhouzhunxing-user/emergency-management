-- 批 1C · 排班管理深度闭环（D-12/D-13/D-14/D-15）
-- 1. 排班主表补审计字段；2. 人员快照；3. 变更流水；4. 排班通知规则。
-- 本脚本只新增结构、回填存量数据，不修改 V1-V141。

-- ---------------------------------------------------------------------------
-- 1) 排班主表审计字段
-- ---------------------------------------------------------------------------
ALTER TABLE `emg_duty_schedule`
    ADD COLUMN `version`      int      NOT NULL DEFAULT 1 COMMENT '发布/变更版本号' AFTER `status`,
    ADD COLUMN `publish_by`   bigint            DEFAULT NULL COMMENT '最近发布人ID' AFTER `version`,
    ADD COLUMN `publish_time` datetime          DEFAULT NULL COMMENT '最近发布时间' AFTER `publish_by`,
    ADD COLUMN `change_count` int      NOT NULL DEFAULT 0 COMMENT '发布后临时调班次数' AFTER `publish_time`;

UPDATE `emg_duty_schedule`
SET `publish_by`   = COALESCE(`update_by`, `create_by`),
    `publish_time` = COALESCE(`update_time`, `create_time`),
    `version`      = 1
WHERE `status` = 'PUBLISHED'
  AND `deleted` = 0
  AND `publish_time` IS NULL;

-- ---------------------------------------------------------------------------
-- 2) 人员快照：发布/调班时固化班组名称、组长与成员
-- ---------------------------------------------------------------------------
CREATE TABLE `emg_duty_schedule_member_snapshot` (
    `snapshot_id` bigint       NOT NULL AUTO_INCREMENT COMMENT '快照ID',
    `schedule_id` bigint       NOT NULL COMMENT '排班ID',
    `org_id`      bigint       NOT NULL COMMENT '所属机构ID',
    `group_id`    bigint       NOT NULL COMMENT '班组ID',
    `group_name`  varchar(100) NOT NULL COMMENT '发布时班组名称',
    `user_id`     bigint       NOT NULL COMMENT '用户ID',
    `nick_name`   varchar(100) NOT NULL COMMENT '发布时姓名',
    `is_leader`   tinyint      NOT NULL DEFAULT 0 COMMENT '是否组长：1是，0否',
    `sort_order`  int          NOT NULL DEFAULT 0 COMMENT '组内排序',
    `create_time` datetime              DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`snapshot_id`) USING BTREE,
    UNIQUE KEY `uk_sched_snap_group_user` (`schedule_id`, `group_id`, `user_id`),
    KEY `idx_sched_snap_org_user` (`org_id`, `user_id`, `schedule_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-排班人员快照';

-- 存量已发布排班：按当前班组、组长与成员回填快照。
-- 组长可能不在 group_member 中，因此用 UNION ALL 合并组长行，再按 group/user 去重。
INSERT IGNORE INTO `emg_duty_schedule_member_snapshot`
(`schedule_id`, `org_id`, `group_id`, `group_name`, `user_id`, `nick_name`, `is_leader`, `sort_order`)
SELECT DISTINCT s.`schedule_id`, s.`org_id`, g.`group_id`, g.`group_name`,
       u.`user_id`, u.`nick_name`,
       CASE WHEN g.`leader_id` = u.`user_id` THEN 1 ELSE 0 END,
       COALESCE(m.`sort_order`, 0)
FROM `emg_duty_schedule` s
         JOIN `emg_duty_schedule_cell` c ON c.`schedule_id` = s.`schedule_id`
         JOIN `emg_duty_group` g ON g.`group_id` = c.`group_id`
         JOIN (
             SELECT `group_id`, `user_id`, MIN(`sort_order`) AS `sort_order`
             FROM (
                 SELECT `group_id`, `user_id`, `sort_order`
                 FROM `emg_duty_group_member`
                 UNION ALL
                 SELECT `group_id`, `leader_id`, 0
                 FROM `emg_duty_group`
                 WHERE `leader_id` IS NOT NULL
             ) x
             GROUP BY `group_id`, `user_id`
         ) m ON m.`group_id` = g.`group_id`
         JOIN `sys_user` u ON u.`user_id` = m.`user_id`
WHERE s.`status` = 'PUBLISHED'
  AND s.`deleted` = 0;

-- ---------------------------------------------------------------------------
-- 3) 排班变更流水
-- ---------------------------------------------------------------------------
CREATE TABLE `emg_duty_schedule_log` (
    `log_id`             bigint       NOT NULL AUTO_INCREMENT COMMENT '流水ID',
    `schedule_id`        bigint       NOT NULL COMMENT '排班ID',
    `org_id`             bigint       NOT NULL COMMENT '所属机构ID',
    `schedule_month`     varchar(7)   NOT NULL COMMENT '排班月份',
    `action`             varchar(24)  NOT NULL COMMENT 'GENERATE生成/PUBLISH发布/WITHDRAW撤回/ADJUST临时调班',
    `version`            int          NOT NULL DEFAULT 1 COMMENT '操作后版本号',
    `duty_date`          date                  DEFAULT NULL COMMENT '临时调班日期',
    `shift_id`           bigint                DEFAULT NULL COMMENT '班次ID',
    `shift_name`         varchar(100)          DEFAULT NULL COMMENT '班次名称',
    `before_group_id`    bigint                DEFAULT NULL COMMENT '变更前班组ID',
    `before_group_name`  varchar(100)          DEFAULT NULL COMMENT '变更前班组名称',
    `after_group_id`     bigint                DEFAULT NULL COMMENT '变更后班组ID',
    `after_group_name`   varchar(100)          DEFAULT NULL COMMENT '变更后班组名称',
    `swapped_shift_id`   bigint                DEFAULT NULL COMMENT '同日互换的对侧班次ID',
    `swapped_shift_name` varchar(100)          DEFAULT NULL COMMENT '同日互换的对侧班次名称',
    `reason`             varchar(300)          DEFAULT NULL COMMENT '调班或操作说明',
    `operator_id`        bigint                DEFAULT NULL COMMENT '操作人ID',
    `operator_name`      varchar(100)          DEFAULT NULL COMMENT '操作人姓名',
    `occurred_at`        datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间',
    PRIMARY KEY (`log_id`) USING BTREE,
    KEY `idx_sched_log_schedule` (`schedule_id`, `log_id`),
    KEY `idx_sched_log_org_month` (`org_id`, `schedule_month`, `occurred_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='应急值守-排班变更流水';

-- 存量已发布排班补 1 条初始 PUBLISH 流水，保证历史排班变更记录不为空。
INSERT INTO `emg_duty_schedule_log`
(`schedule_id`, `org_id`, `schedule_month`, `action`, `version`, `reason`,
 `operator_id`, `operator_name`, `occurred_at`)
SELECT s.`schedule_id`, s.`org_id`, s.`schedule_month`, 'PUBLISH', COALESCE(s.`version`, 1),
       '历史排班初始化归档',
       COALESCE(s.`publish_by`, s.`update_by`, s.`create_by`),
       COALESCE(u.`nick_name`, '系统'),
       COALESCE(s.`publish_time`, s.`update_time`, s.`create_time`)
FROM `emg_duty_schedule` s
         LEFT JOIN `sys_user` u
                   ON u.`user_id` = COALESCE(s.`publish_by`, s.`update_by`, s.`create_by`)
WHERE s.`status` = 'PUBLISHED'
  AND s.`deleted` = 0
  AND NOT EXISTS (
      SELECT 1 FROM `emg_duty_schedule_log` l
      WHERE l.`schedule_id` = s.`schedule_id` AND l.`action` = 'PUBLISH'
  );

-- ---------------------------------------------------------------------------
-- 4) 排班通知规则（系统默认，org_id=0；接收人由业务代码按实际参与人员传入）
-- ---------------------------------------------------------------------------
INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`,
 `receiver_roles`, `receiver_user_ids`, `channels`, `escalate_minutes`,
 `escalate_roles`, `sort_order`, `description`)
SELECT 0, 'SCHEDULE_PUBLISHED', '排班发布通知', '应急值守', 'INFO', 1,
       NULL, NULL, 'SITE', 0, NULL, 20,
       '月度排班发布后通知当月参与值班的班组长和组员'
WHERE NOT EXISTS (
    SELECT 1 FROM `emg_duty_notice_rule`
    WHERE `org_id` = 0 AND `scene_code` = 'SCHEDULE_PUBLISHED'
);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`,
 `receiver_roles`, `receiver_user_ids`, `channels`, `escalate_minutes`,
 `escalate_roles`, `sort_order`, `description`)
SELECT 0, 'SCHEDULE_ADJUSTED', '排班临时调班通知', '应急值守', 'WARN', 1,
       NULL, NULL, 'SITE', 0, NULL, 21,
       '已发布排班临时调班后通知受影响班组的组长和组员'
WHERE NOT EXISTS (
    SELECT 1 FROM `emg_duty_notice_rule`
    WHERE `org_id` = 0 AND `scene_code` = 'SCHEDULE_ADJUSTED'
);

INSERT INTO `emg_duty_notice_rule`
(`org_id`, `scene_code`, `scene_name`, `module`, `level`, `enabled`,
 `receiver_roles`, `receiver_user_ids`, `channels`, `escalate_minutes`,
 `escalate_roles`, `sort_order`, `description`)
SELECT 0, 'SCHEDULE_NEXT_MONTH_DUE', '下月排班未发布提醒', '应急值守', 'WARN', 1,
       NULL, NULL, 'SITE', 0, NULL, 22,
       '每月25日起提醒排班管理员尽快生成并发布次月值班排班'
WHERE NOT EXISTS (
    SELECT 1 FROM `emg_duty_notice_rule`
    WHERE `org_id` = 0 AND `scene_code` = 'SCHEDULE_NEXT_MONTH_DUE'
);

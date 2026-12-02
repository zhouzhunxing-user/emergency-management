-- WP-11 应急值守整改：交接审核开关、考勤达标线、申诉结果标记与历史数据清理。

ALTER TABLE `emg_duty_attendance_rule`
    ADD COLUMN `handover_review_required` tinyint NOT NULL DEFAULT 0 COMMENT '交接是否需要主管审核：1是，0否' AFTER `reminder_enabled`,
    ADD COLUMN `assessment_pass_rate`     int     NOT NULL DEFAULT 95 COMMENT '考勤考核达标线（百分比）' AFTER `handover_review_required`;

ALTER TABLE `emg_duty_attendance`
    ADD COLUMN `appeal_passed` tinyint NOT NULL DEFAULT 0 COMMENT '申诉是否已通过：1是，0否' AFTER `makeup_time`;

CREATE INDEX `idx_duty_attendance_appeal` ON `emg_duty_attendance` (`appeal_passed`);

-- 清理记录人/责任人为系统管理员的历史业务数据：改到本机构第一位启用值班长
UPDATE `emg_duty_record` r
SET r.`owner_id` = (SELECT u2.`user_id`
                    FROM `sys_user` u2
                             JOIN `sys_user_role` ur2 ON ur2.`user_id` = u2.`user_id`
                             JOIN `sys_role` ro2 ON ro2.`role_id` = ur2.`role_id` AND ro2.`role_code` = 'DUTY_LEADER'
                    WHERE u2.`org_id` = r.`org_id` AND u2.`deleted` = 0 AND u2.`status` = 1
                    ORDER BY u2.`user_id` LIMIT 1),
    r.`owner_name` = (SELECT u2.`nick_name`
                      FROM `sys_user` u2
                               JOIN `sys_user_role` ur2 ON ur2.`user_id` = u2.`user_id`
                               JOIN `sys_role` ro2 ON ro2.`role_id` = ur2.`role_id` AND ro2.`role_code` = 'DUTY_LEADER'
                      WHERE u2.`org_id` = r.`org_id` AND u2.`deleted` = 0 AND u2.`status` = 1
                      ORDER BY u2.`user_id` LIMIT 1)
WHERE r.`deleted` = 0
  AND EXISTS (SELECT 1
              FROM `sys_user` u
                       JOIN `sys_user_role` ur ON ur.`user_id` = u.`user_id`
                       JOIN `sys_role` ro ON ro.`role_id` = ur.`role_id` AND ro.`role_code` = 'SYS_ADMIN'
              WHERE u.`user_id` = r.`owner_id`)
  AND EXISTS (SELECT 1
              FROM `sys_user` u3
                       JOIN `sys_user_role` ur3 ON ur3.`user_id` = u3.`user_id`
                       JOIN `sys_role` ro3 ON ro3.`role_id` = ur3.`role_id` AND ro3.`role_code` = 'DUTY_LEADER'
              WHERE u3.`org_id` = r.`org_id` AND u3.`deleted` = 0 AND u3.`status` = 1);

UPDATE `emg_duty_patrol_task` t
SET t.`owner_id` = (SELECT u2.`user_id`
                    FROM `sys_user` u2
                             JOIN `sys_user_role` ur2 ON ur2.`user_id` = u2.`user_id`
                             JOIN `sys_role` ro2 ON ro2.`role_id` = ur2.`role_id` AND ro2.`role_code` = 'DUTY_LEADER'
                    WHERE u2.`org_id` = t.`org_id` AND u2.`deleted` = 0 AND u2.`status` = 1
                    ORDER BY u2.`user_id` LIMIT 1),
    t.`owner_name` = (SELECT u2.`nick_name`
                      FROM `sys_user` u2
                               JOIN `sys_user_role` ur2 ON ur2.`user_id` = u2.`user_id`
                               JOIN `sys_role` ro2 ON ro2.`role_id` = ur2.`role_id` AND ro2.`role_code` = 'DUTY_LEADER'
                      WHERE u2.`org_id` = t.`org_id` AND u2.`deleted` = 0 AND u2.`status` = 1
                      ORDER BY u2.`user_id` LIMIT 1)
WHERE t.`deleted` = 0
  AND EXISTS (SELECT 1
              FROM `sys_user` u
                       JOIN `sys_user_role` ur ON ur.`user_id` = u.`user_id`
                       JOIN `sys_role` ro ON ro.`role_id` = ur.`role_id` AND ro.`role_code` = 'SYS_ADMIN'
              WHERE u.`user_id` = t.`owner_id`)
  AND EXISTS (SELECT 1
              FROM `sys_user` u3
                       JOIN `sys_user_role` ur3 ON ur3.`user_id` = u3.`user_id`
                       JOIN `sys_role` ro3 ON ro3.`role_id` = ur3.`role_id` AND ro3.`role_code` = 'DUTY_LEADER'
              WHERE u3.`org_id` = t.`org_id` AND u3.`deleted` = 0 AND u3.`status` = 1);

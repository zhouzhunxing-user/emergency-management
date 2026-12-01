-- 台账复核与巡查整改共用闭环字段；历史记录默认无需复核，新办结记录进入待复核。
ALTER TABLE `emg_duty_record`
    ADD COLUMN `review_status` varchar(20) NOT NULL DEFAULT 'NOT_REQUIRED' COMMENT '复核状态：NOT_REQUIRED/PENDING/APPROVED/RETURNED' AFTER `completed_at`,
    ADD COLUMN `review_comment` varchar(1000) DEFAULT NULL COMMENT '最近一次复核意见' AFTER `review_status`,
    ADD COLUMN `reviewer_id` bigint DEFAULT NULL COMMENT '最近一次复核人ID' AFTER `review_comment`,
    ADD COLUMN `reviewed_at` datetime DEFAULT NULL COMMENT '最近一次复核时间' AFTER `reviewer_id`,
    ADD COLUMN `correction_deadline` datetime DEFAULT NULL COMMENT '整改期限' AFTER `reviewed_at`;

INSERT INTO `sys_menu`
(`menu_id`, `parent_id`, `sort_order`, `menu_name`, `menu_type`, `route`, `component`, `perms`, `icon`, `visible`, `status`, `is_cache`)
VALUES (1910, 19, 11, '复核事项', 'F', NULL, NULL, 'emg:duty:record:review', NULL, 0, 1, 0);

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, 1910
FROM `sys_role` r
WHERE r.`role_code` IN ('SYS_ADMIN', 'BUSINESS_ADMIN', 'DUTY_LEADER')
  AND r.`deleted` = 0 AND r.`status` = 1
  AND NOT EXISTS (SELECT 1 FROM `sys_role_menu` rm WHERE rm.`role_id` = r.`role_id` AND rm.`menu_id` = 1910);

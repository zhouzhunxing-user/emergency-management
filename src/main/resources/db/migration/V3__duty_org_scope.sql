-- 应急业务表增加组织与班次字段，用于按 JWT 当前单位隔离数据。
ALTER TABLE `emg_duty_record`
    ADD COLUMN `org_id` bigint NULL COMMENT '所属机构ID' AFTER `assignee_id`,
    ADD COLUMN `shift_id` bigint NULL COMMENT '班次ID' AFTER `org_id`;

-- 历史记录回填到河北省交通运输厅，再收紧为非空。
UPDATE `emg_duty_record` SET `org_id` = 1 WHERE `org_id` IS NULL;
ALTER TABLE `emg_duty_record`
    MODIFY COLUMN `org_id` bigint NOT NULL COMMENT '所属机构ID',
    ADD KEY `idx_emg_duty_record_org` (`org_id`);

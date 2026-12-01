-- 补齐考勤表的公共审计字段，与 BaseEntity 保持一致。

ALTER TABLE `emg_duty_attendance`
    ADD COLUMN `create_by` bigint DEFAULT NULL COMMENT '创建者' AFTER `raw_payload`,
    ADD COLUMN `update_by` bigint DEFAULT NULL COMMENT '更新者' AFTER `create_by`;

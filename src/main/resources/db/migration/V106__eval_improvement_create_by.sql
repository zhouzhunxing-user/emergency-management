-- WP-26 修复评估改进项缺少 create_by 公共审计字段。

ALTER TABLE `emg_eval_improvement`
    ADD COLUMN `create_by` bigint DEFAULT NULL COMMENT '创建者' AFTER `assurance_task_id`;

-- 预案修订稿与复审登记：已发布预案修订期间保留原版本继续生效。

ALTER TABLE `emg_plan_doc`
    ADD COLUMN `revision_of` bigint DEFAULT NULL COMMENT '修订来源预案ID' AFTER `template_id`,
    ADD COLUMN `last_review_date` date DEFAULT NULL COMMENT '最近复审日期' AFTER `review_due_date`;

-- 历史数据无需回填：修订稿为本次上线后新增，存量预案保持原状态。

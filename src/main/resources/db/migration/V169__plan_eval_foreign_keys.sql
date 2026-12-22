-- 预案与评估外键补齐：专家评价关联应急专家库，奖惩建议关联机构/部门/人员对象。
-- 1) emg_plan_review 补充 expert_id，专家评价可回溯到专家库档案；
-- 2) emg_eval_reward 补充 target_id，机构/部门/人员对象可回溯到系统主键，手工录入保持 NULL。

ALTER TABLE `emg_plan_review`
    ADD COLUMN `expert_id` bigint DEFAULT NULL COMMENT '关联应急专家库ID' AFTER `disposal_id`,
    ADD KEY `idx_plan_review_expert` (`expert_id`);

ALTER TABLE `emg_eval_reward`
    ADD COLUMN `target_id` bigint DEFAULT NULL COMMENT '关联机构/部门/人员ID（手工录入为NULL）' AFTER `target_type`,
    ADD KEY `idx_eval_reward_target` (`target_type`, `target_id`);

-- 应急预案模块主流程增强：演练与培训方式、模拟推演节点检核、整改闭环、预案联动修订与参演人员关联。
-- 幂等为 emg_plan_drill 增量加列（通过 information_schema.COLUMNS 判断）。

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_plan_drill` ADD COLUMN `participant_ids` varchar(500) DEFAULT NULL COMMENT ''关联应急人员ID列表(逗号分隔)'' AFTER `participants`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_plan_drill' AND COLUMN_NAME = 'participant_ids');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_plan_drill` ADD COLUMN `drill_mode` varchar(20) NOT NULL DEFAULT ''FIELD'' COMMENT ''方式 FIELD现场/DESKTOP桌面模拟推演/TRAINING专题培训'' AFTER `drill_type`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_plan_drill' AND COLUMN_NAME = 'drill_mode');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_plan_drill` ADD COLUMN `sim_steps_json` mediumtext DEFAULT NULL COMMENT ''简版模拟推演节点检核JSON'' AFTER `issues`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_plan_drill' AND COLUMN_NAME = 'sim_steps_json');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_plan_drill` ADD COLUMN `rectify_status` varchar(20) NOT NULL DEFAULT ''NONE'' COMMENT ''整改状态 NONE无需整改/PENDING待整改/DONE已整改'' AFTER `sim_steps_json`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_plan_drill' AND COLUMN_NAME = 'rectify_status');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_plan_drill` ADD COLUMN `rectify_owner` varchar(100) DEFAULT NULL COMMENT ''整改责任人'' AFTER `rectify_status`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_plan_drill' AND COLUMN_NAME = 'rectify_owner');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_plan_drill` ADD COLUMN `rectify_due_date` date DEFAULT NULL COMMENT ''整改期限'' AFTER `rectify_owner`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_plan_drill' AND COLUMN_NAME = 'rectify_due_date');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_plan_drill` ADD COLUMN `rectify_note` varchar(500) DEFAULT NULL COMMENT ''整改完成说明'' AFTER `rectify_due_date`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_plan_drill' AND COLUMN_NAME = 'rectify_note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql := (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `emg_plan_drill` ADD COLUMN `revised_plan_id` bigint DEFAULT NULL COMMENT ''关联修订生成的预案ID'' AFTER `rectify_note`',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'emg_plan_drill' AND COLUMN_NAME = 'revised_plan_id');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

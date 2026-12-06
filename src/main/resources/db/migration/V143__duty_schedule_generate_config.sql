-- 批 1C 续：D-17 / D-18 排班生成参数快照
-- 说明：V142 已上线，严禁回改；本脚本只做增量字段。
-- 字段用途：记录最近一次自动生成排班的参数（template / shiftIds / groupIds / daysPerTurn / direction），
--          供次月「承接上月轮转」推算续接班组、班次与 initialTurnOffset。

SET @col_exists := (
    SELECT COUNT(1)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'emg_duty_schedule'
      AND COLUMN_NAME = 'generate_config'
);

SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE `emg_duty_schedule` ADD COLUMN `generate_config` varchar(500) DEFAULT NULL COMMENT ''最近一次自动生成参数快照JSON（供次月承接复用）'' AFTER `change_count`',
    'SELECT 1');

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

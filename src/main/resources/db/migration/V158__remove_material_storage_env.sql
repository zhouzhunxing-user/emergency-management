-- 移除物资与仓库的存储环境字段及环境不匹配校验：
-- 1) 清理废弃字典 emg_storage_env（平台公共项与各机构覆写项一并删除）；
-- 2) 删除 emg_resource_material.storage_requirement 列；
-- 3) 删除 emg_resource_warehouse.temperature_type 列。
-- 说明：本脚本全部语句可重复执行（幂等）。

-- 1. 清理废弃字典
DELETE FROM `sys_dict_data` WHERE `dict_type` = 'emg_storage_env';
DELETE FROM `sys_dict_type` WHERE `dict_type` = 'emg_storage_env';

-- 2. 删除物资存储环境要求列
SET @v158_material_col_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'emg_resource_material'
      AND COLUMN_NAME = 'storage_requirement'
);
SET @v158_sql = IF(
    @v158_material_col_exists > 0,
    'ALTER TABLE `emg_resource_material` DROP COLUMN `storage_requirement`',
    'SELECT 1'
);
PREPARE v158_stmt FROM @v158_sql;
EXECUTE v158_stmt;
DEALLOCATE PREPARE v158_stmt;

-- 3. 删除仓库温控类型列
SET @v158_warehouse_col_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'emg_resource_warehouse'
      AND COLUMN_NAME = 'temperature_type'
);
SET @v158_sql = IF(
    @v158_warehouse_col_exists > 0,
    'ALTER TABLE `emg_resource_warehouse` DROP COLUMN `temperature_type`',
    'SELECT 1'
);
PREPARE v158_stmt FROM @v158_sql;
EXECUTE v158_stmt;
DEALLOCATE PREPARE v158_stmt;

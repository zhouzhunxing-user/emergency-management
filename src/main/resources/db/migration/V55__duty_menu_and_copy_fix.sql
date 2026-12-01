-- 收发文入口在「信息记录」，菜单归属同步到信息记录，避免权限树与实际入口错位。
UPDATE `sys_menu`
SET `parent_id` = 19,
    `sort_order` = 20
WHERE `menu_id` BETWEEN 2219 AND 2222
  AND `deleted` = 0;

-- 清理演示数据中的“模拟”措辞，避免业务界面出现实现痕迹。
UPDATE `emg_duty_transfer_task`
SET `description` = REPLACE(`description`, '模拟客服转办数据。', '客服转办演练数据。')
WHERE `task_no` LIKE 'ZB-DEMO-%'
  AND `description` LIKE '%模拟客服转办数据%';

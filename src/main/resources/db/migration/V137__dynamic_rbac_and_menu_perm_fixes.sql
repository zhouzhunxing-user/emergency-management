-- 批 0 · G-04：区域坐标维护按钮归位到「一张图」。
-- 该按钮 7721（visual:region:edit）原先挂在「报表与报告」（55），实际维护的是一张图区域坐标，与报表无关。
-- 只改挂载关系，不改权限码，已授权的角色不受影响。
UPDATE `sys_menu`
SET `parent_id` = 54
WHERE `menu_id` = 7721
  AND `deleted` = 0
  AND `parent_id` = 55;

-- 应急资源电话统一展示完整号码：
-- 1) 补全人员、驾驶员演示数据中的脱敏占位号码；
-- 2) 补全值守记录演示数据中的脱敏联系电话（新建库回放种子脚本时生效）；
-- 3) 移除仅用于驾驶员电话脱敏的按钮权限。

UPDATE `emg_resource_rescue_staff`
SET `phone` = CASE `staff_id`
    WHEN 1 THEN '13731264403'
    WHEN 2 THEN '13832285511'
    WHEN 3 THEN '13831221101'
    WHEN 4 THEN '13932282202'
    WHEN 5 THEN '13582215505'
    WHEN 6 THEN '13463226606'
    WHEN 7 THEN '13833288808'
    WHEN 8 THEN '13931299909'
    WHEN 9 THEN '13831285566'
    WHEN 10 THEN '13673228899'
    ELSE `phone`
END
WHERE `phone` LIKE '%*%'
  AND `staff_id` BETWEEN 1 AND 10;

UPDATE `emg_resource_transport_driver`
SET `phone` = CASE `driver_id`
    WHEN 1 THEN '13831282201'
    WHEN 2 THEN '13932283302'
    WHEN 3 THEN '13631225504'
    WHEN 4 THEN '13582236605'
    WHEN 5 THEN '13463227706'
    WHEN 6 THEN '13231229908'
    ELSE `phone`
END
WHERE `phone` LIKE '%*%'
  AND `driver_id` BETWEEN 1 AND 6;

UPDATE `emg_duty_record`
SET `contact_phone` = CASE `record_no`
    WHEN 'XX-JS-202612-001' THEN '13831266101'
    WHEN 'XX-JS-202612-002' THEN '13932283202'
    WHEN 'XX-JS-202612-004' THEN '0312-8321110'
    WHEN 'XX-JS-202612-006' THEN '0312-8321220'
    WHEN 'XX-JS-202612-008' THEN '13731268808'
    WHEN 'XX-JS-202612-010' THEN '0311-8321330'
    ELSE `contact_phone`
END
WHERE `contact_phone` LIKE '%*%'
  AND `record_no` IN ('XX-JS-202612-001', 'XX-JS-202612-002', 'XX-JS-202612-004',
                      'XX-JS-202612-006', 'XX-JS-202612-008', 'XX-JS-202612-010');

DELETE FROM `sys_role_menu` WHERE `menu_id` = 7345;
DELETE FROM `sys_menu` WHERE `menu_id` = 7345 AND `perms` = 'resource:transport:phone';

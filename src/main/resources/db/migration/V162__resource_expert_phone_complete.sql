-- 专家库联系方式补全：将演示数据中的脱敏占位号码替换为完整联系电话，
-- 使专家台账列表与「专家通讯录」导出统一展示可直接拨打的号码。
UPDATE `emg_resource_expert`
SET `phone` = CASE CONCAT(`org_id`, ':', `expert_name`)
    WHEN '1:王建国' THEN '13803172210'
    WHEN '1:刘敏'   THEN '13931283021'
    WHEN '1:赵明'   THEN '13785124415'
    WHEN '1:孙丽'   THEN '13663215526'
    WHEN '2:张海峰' THEN '13730285510'
    WHEN '4:李国强' THEN '13931203101'
    WHEN '4:赵敏'   THEN '13731625202'
    WHEN '4:孙浩'   THEN '13673227303'
    ELSE `phone`
END
WHERE `phone` LIKE '%*%'
  AND CONCAT(`org_id`, ':', `expert_name`) IN
      ('1:王建国', '1:刘敏', '1:赵明', '1:孙丽', '2:张海峰', '4:李国强', '4:赵敏', '4:孙浩');

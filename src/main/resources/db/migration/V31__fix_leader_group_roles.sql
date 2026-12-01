-- 修正 V29/V30 组长账号的角色授权：应为本机构 DUTY_LEADER + DUTY_OPERATOR，
-- 原公式 2001+org*3 实际指向了下一机构的 BUSINESS_ADMIN，且 org5 写入了不存在的 2016。

DELETE FROM `sys_user_role`
WHERE `user_id` IN (
    16002, 16003, 16004,
    17002, 17003, 17004,
    18002, 18003, 18004,
    19002, 19003, 19004,
    20002, 20003, 20004
);

INSERT INTO `sys_user_role` (`user_id`, `role_id`)
SELECT u.`user_id`, 2000 + u.`org_id` * 3
FROM `sys_user` u
WHERE u.`user_id` IN (
    16002, 16003, 16004,
    17002, 17003, 17004,
    18002, 18003, 18004,
    19002, 19003, 19004,
    20002, 20003, 20004
)
  AND u.`deleted` = 0;

INSERT INTO `sys_user_role` (`user_id`, `role_id`)
SELECT u.`user_id`, 1999 + u.`org_id` * 3
FROM `sys_user` u
WHERE u.`user_id` IN (
    16002, 16003, 16004,
    17002, 17003, 17004,
    18002, 18003, 18004,
    19002, 19003, 19004,
    20002, 20003, 20004
)
  AND u.`deleted` = 0;

-- 清理全表其它指向不存在角色的授权行。
DELETE ur
FROM `sys_user_role` ur
LEFT JOIN `sys_role` r ON r.`role_id` = ur.`role_id`
WHERE r.`role_id` IS NULL;

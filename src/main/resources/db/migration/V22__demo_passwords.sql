-- 统一各级演示账号密码，便于按角色验证菜单与按钮权限。
-- 生产环境请删除演示账号或修改默认密码。
UPDATE `sys_user`
SET `password` = CASE
    WHEN `username` LIKE '%\_leader' THEN '$2b$10$cjxferL7Vg6eH58cXTNHyOlxdRLlckkbSwPjeZar3A5tYgCCi1Myi'
    WHEN `username` LIKE '%\_operator' THEN '$2b$10$OwFJIcWZ5GHEgR1zDUDq8e9uShqGYD4XXPIfKC7fpPpwYCGV4Z7sO'
    ELSE '$2b$10$gbu7q49XeKB3DGvlUBkvDutotVLS02bFBRv1uFr0C9gG1JHMX0VOG'
END
WHERE `deleted` = 0
  AND `username` REGEXP '^(prov|jt|gs|js|sa)_(admin|leader|operator)$';

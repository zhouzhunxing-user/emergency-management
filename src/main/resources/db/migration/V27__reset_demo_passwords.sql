-- 演示环境统一登录密码，生产环境必须修改或删除默认密码。
UPDATE `sys_user`
SET `password` = '$2b$10$lcRfcRhzG8uVi9e4AJ/LE.FkkRXve6u/j6CW9Fne7ECegMjfqMoS2'
WHERE `deleted` = 0;

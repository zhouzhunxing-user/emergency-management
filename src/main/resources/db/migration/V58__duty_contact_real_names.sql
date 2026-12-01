-- 个人通讯录中仍引用旧占位姓名的条目，按同一套映射刷新。
CREATE TEMPORARY TABLE `tmp_contact_name_map` (
    `old_name` VARCHAR(50) NOT NULL,
    `new_name` VARCHAR(50) NOT NULL
);

INSERT INTO `tmp_contact_name_map` (`old_name`, `new_name`) VALUES
('省厅管理员', '张建国'),
('交投管理员', '周振国'),
('高速管理员', '郑海涛'),
('京石管理员', '刘振华'),
('石安管理员', '何志强'),
('交投值班长01', '马国庆'),
('高速值班长01', '吴春雷'),
('京石值班长01', '高鹏'),
('石安值班长01', '许文军');

UPDATE `emg_duty_contact` c
    JOIN `tmp_contact_name_map` m ON c.`display_name` = m.`old_name`
SET c.`display_name` = m.`new_name`;

DROP TEMPORARY TABLE `tmp_contact_name_map`;

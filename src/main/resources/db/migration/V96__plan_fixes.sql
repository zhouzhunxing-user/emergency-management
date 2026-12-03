-- WP-13 应急预案整改：预案与模板数据来源、预案编制菜单收口。

ALTER TABLE `emg_plan_doc`
    ADD COLUMN `data_source` varchar(30) NOT NULL DEFAULT 'MANUAL' COMMENT '数据来源 MANUAL/IMPORT/DEMO' AFTER `source`;

ALTER TABLE `emg_plan_template`
    ADD COLUMN `data_source` varchar(30) NOT NULL DEFAULT 'MANUAL' COMMENT '数据来源 MANUAL/IMPORT/DEMO' AFTER `status`;

-- 本迁移之前已有的预案与模板均为演示数据
UPDATE `emg_plan_doc` SET `data_source` = 'DEMO';
UPDATE `emg_plan_template` SET `data_source` = 'DEMO';

-- P-07 预案编制不再作为侧栏菜单，保留路由供预案库进入（前端已注册静态路由）
UPDATE `sys_menu` SET `visible` = 0 WHERE `menu_id` = 7420;

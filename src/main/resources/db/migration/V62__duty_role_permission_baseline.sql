-- 应急值守模块角色权限基线：各机构 管理员 / 值班长 / 值班员 统一按下表重置，覆盖历史迁移里的零散修补。
-- 范围仅限「应急值守」目录下的页面与按钮 + 「业务配置」（值守班次/班组/考勤规则/特殊日期/巡查标准），
-- 不动工作台、系统管理，也不动系统管理员（SYS_ADMIN）。
-- 相对旧基线的变化：值班长 +登记/编辑/删除事项、上传附件；值班员 +查看值班安排、查看交接班（只读）；其余保持。
-- 「应急值守」目录本身不带权限码，由菜单查询自动附带，无需绑定。
-- 新建机构的默认三角色由 OrgRoleBaseline（system/service/impl）按同一口径创建，改动本文件的权限清单必须同步改它。

-- 1) 清掉三种角色在值守范围内的旧绑定
DELETE rm FROM sys_role_menu rm
    JOIN sys_role r ON r.role_id = rm.role_id
WHERE r.deleted = 0
  AND r.role_code IN ('BUSINESS_ADMIN', 'DUTY_LEADER', 'DUTY_OPERATOR')
  AND rm.menu_id IN (
      SELECT menu_id FROM (
          SELECT m.menu_id
          FROM sys_menu m
          WHERE m.menu_id = 70 OR m.parent_id = 70
             OR m.parent_id = 10
             OR m.parent_id IN (SELECT p.menu_id FROM sys_menu p WHERE p.parent_id = 10)
      ) scope);

-- 2) 管理员：值守模块全部按钮（全局考勤同步批次仅系统管理员）+ 业务配置全部
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
FROM sys_role r
         JOIN sys_menu m ON m.deleted = 0 AND m.status = 1
    AND ((m.perms LIKE 'emg:duty:%' AND m.perms <> 'emg:duty:attendance:sync-log')
         OR m.perms LIKE 'emg:config:%')
WHERE r.deleted = 0 AND r.role_code = 'BUSINESS_ADMIN';

-- 3) 值班长：本班运行管理。排班只做“设置组长”，生成/调整/发布/撤回留给管理员
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
FROM sys_role r
         JOIN sys_menu m ON m.deleted = 0 AND m.status = 1
    AND m.perms IN (
        'emg:duty:schedule:list', 'emg:duty:schedule:leader',
        'emg:duty:attendance:list', 'emg:duty:attendance:handle', 'emg:duty:attendance:export',
        'emg:duty:attendance:apply', 'emg:duty:attendance:approve',
        'emg:duty:attendance:registry:list', 'emg:duty:attendance:registry:edit', 'emg:duty:attendance:registry:export',
        'emg:duty:record:list', 'emg:duty:record:view', 'emg:duty:record:create', 'emg:duty:record:edit',
        'emg:duty:record:delete', 'emg:duty:record:process', 'emg:duty:record:assign', 'emg:duty:record:focus',
        'emg:duty:record:archive', 'emg:duty:record:export', 'emg:duty:record:attachment', 'emg:duty:record:review',
        'emg:duty:document:list', 'emg:duty:document:create', 'emg:duty:document:approve', 'emg:duty:document:distribute',
        'emg:duty:comm:list', 'emg:duty:comm:register',
        'emg:duty:complaint:dispatch', 'emg:duty:complaint:work',
        'emg:duty:directory:list', 'emg:duty:directory:edit', 'emg:duty:directory:export',
        'emg:duty:transfer:dispatch', 'emg:duty:transfer:approve', 'emg:duty:transfer:work',
        'emg:duty:patrol:list', 'emg:duty:patrol:report', 'emg:duty:patrol:create', 'emg:duty:patrol:assign',
        'emg:duty:patrol:review',
        'emg:duty:handover:list', 'emg:duty:handover:create', 'emg:duty:handover:sign', 'emg:duty:handover:assign',
        'emg:duty:handover:export', 'emg:duty:handover:delete', 'emg:duty:handover:review')
WHERE r.deleted = 0 AND r.role_code = 'DUTY_LEADER';

-- 4) 值班员：执行层。能看排班和交接班，能登记/办理/上报，不能审核、归档、分派、签字
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
FROM sys_role r
         JOIN sys_menu m ON m.deleted = 0 AND m.status = 1
    AND m.perms IN (
        'emg:duty:schedule:list',
        'emg:duty:attendance:list', 'emg:duty:attendance:apply',
        'emg:duty:record:list', 'emg:duty:record:view', 'emg:duty:record:create', 'emg:duty:record:edit',
        'emg:duty:record:delete', 'emg:duty:record:process', 'emg:duty:record:assign', 'emg:duty:record:export',
        'emg:duty:record:attachment',
        'emg:duty:document:list', 'emg:duty:document:create', 'emg:duty:document:distribute',
        'emg:duty:comm:list', 'emg:duty:comm:register',
        'emg:duty:complaint:work',
        'emg:duty:directory:list', 'emg:duty:directory:edit', 'emg:duty:directory:export',
        'emg:duty:transfer:dispatch', 'emg:duty:transfer:work',
        'emg:duty:patrol:list', 'emg:duty:patrol:report',
        'emg:duty:handover:list')
WHERE r.deleted = 0 AND r.role_code = 'DUTY_OPERATOR';

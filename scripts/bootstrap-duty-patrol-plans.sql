-- After Flyway V45 and bootstrap-duty-data.sql. Use only where initialization data is requested.
-- Seed one managed starter plan per institution that has no plans. Do not modify existing plans or tasks.
START TRANSACTION;

INSERT INTO emg_duty_patrol_plan
    (org_id, plan_name, point_name, camera_id, checklist, owner_id, frequency, weekday, plan_at, starts_on, enabled)
WITH ranked_owners AS (
    SELECT u.org_id, u.user_id, ROW_NUMBER() OVER (PARTITION BY u.org_id ORDER BY u.user_id) AS choice
    FROM sys_user u
    JOIN sys_org o ON o.org_id=u.org_id AND o.status=1 AND o.deleted=0
    WHERE u.status=1 AND u.deleted=0 AND EXISTS (
        SELECT 1 FROM sys_user_role ur JOIN sys_role r ON r.role_id=ur.role_id
        JOIN sys_role_menu rm ON rm.role_id=r.role_id AND rm.menu_id=2303
        WHERE ur.user_id=u.user_id AND r.status=1 AND r.deleted=0
          AND r.role_code IN ('SYS_ADMIN','BUSINESS_ADMIN','DUTY_LEADER')
    )
)
SELECT c.org_id, '道路主线视频巡查', c.point_name, c.camera_id,
       CONCAT('确认画面可播放并记录清晰度', CHAR(10), '确认路面通行情况；发现异常时上报台账'),
       u.user_id, 'DAILY', 0, '09:20:00', UTC_DATE(), 1
FROM emg_duty_patrol_camera c
JOIN ranked_owners u ON u.org_id=c.org_id AND u.choice=1
WHERE c.deleted=0 AND c.video_source='DEMO' AND c.camera_code=CONCAT('INIT-CAM-',c.org_id,'-01')
  AND NOT EXISTS (SELECT 1 FROM emg_duty_patrol_plan p WHERE p.org_id=c.org_id);

COMMIT;

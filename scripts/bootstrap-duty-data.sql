-- Explicit, repeatable development bootstrap after Flyway V43. Does NOT publish a schedule or replace any data.
-- In PowerShell set $OutputEncoding to UTF-8 (no BOM), then pipe Get-Content -Raw -Encoding UTF8 to mysql --default-character-set=utf8mb4.
START TRANSACTION;

INSERT INTO emg_duty_attendance
(org_id,user_id,external_employee_no,external_record_id,attendance_date,shift_name,scheduled_start,scheduled_end,
 check_in_time,check_out_time,attendance_status,late_minutes,early_minutes,work_minutes,sync_time,raw_payload,data_source)
WITH dates AS (
    SELECT DATE('2026-11-23') AS work_date, 0 AS day_no UNION ALL SELECT '2026-11-24',1
    UNION ALL SELECT '2026-11-25',2 UNION ALL SELECT '2026-11-26',3
    UNION ALL SELECT '2026-11-27',4 UNION ALL SELECT '2026-11-28',5
), shifts AS (
    SELECT s.*, ROW_NUMBER() OVER (PARTITION BY org_id ORDER BY start_time,shift_id) AS slot_no
    FROM emg_duty_shift s WHERE status=1 AND deleted=0 AND shift_name IN ('夜班','白班','中班')
), teams AS (
    SELECT g.*, ROW_NUMBER() OVER (PARTITION BY org_id ORDER BY sort_order,group_id) AS group_no,
           COUNT(*) OVER (PARTITION BY org_id) AS group_count
    FROM emg_duty_group g WHERE status=1 AND deleted=0
), roster AS (
    SELECT s.org_id,u.user_id,u.external_employee_no,s.shift_id,s.shift_name,d.work_date,
           TIMESTAMP(d.work_date,s.start_time) AS starts_at,
           TIMESTAMP(DATE_ADD(d.work_date,INTERVAL s.cross_day DAY),s.end_time) AS ends_at,
           CASE MOD(u.user_id + d.day_no * 3 + s.slot_no,13)
               WHEN 1 THEN 'LATE' WHEN 2 THEN 'EARLY' WHEN 3 THEN 'ABSENT' WHEN 4 THEN 'LEAVE' ELSE 'NORMAL' END AS outcome
    FROM dates d CROSS JOIN shifts s
    JOIN teams t ON t.org_id=s.org_id AND t.group_no=1+MOD(d.day_no+s.slot_no-1,t.group_count)
    JOIN emg_duty_group_member m ON m.group_id=t.group_id
    JOIN sys_user u ON u.user_id=m.user_id AND u.org_id=t.org_id
    JOIN sys_org o ON o.org_id=t.org_id AND o.status=1 AND o.deleted=0
    WHERE u.status=1 AND u.deleted=0 AND COALESCE(u.external_employee_no,'')<>''
    AND NOT EXISTS (
      SELECT 1 FROM emg_duty_schedule sc WHERE sc.org_id=t.org_id AND sc.deleted=0
        AND sc.status='PUBLISHED' AND sc.schedule_month=DATE_FORMAT(d.work_date,'%Y-%m')
    )
), punches AS (
    SELECT r.*,
        CASE outcome WHEN 'LATE' THEN DATE_ADD(starts_at,INTERVAL 12 MINUTE)
                     WHEN 'ABSENT' THEN NULL WHEN 'LEAVE' THEN NULL ELSE DATE_SUB(starts_at, INTERVAL 3 MINUTE) END AS in_at,
        CASE outcome WHEN 'EARLY' THEN DATE_SUB(ends_at,INTERVAL 14 MINUTE)
                     WHEN 'ABSENT' THEN NULL WHEN 'LEAVE' THEN NULL ELSE DATE_ADD(ends_at, INTERVAL 2 MINUTE) END AS out_at
    FROM roster r
)
SELECT r.org_id,r.user_id,r.external_employee_no,
       CONCAT('DEMO-DUTY-HIST-',r.org_id,'-',DATE_FORMAT(r.work_date,'%Y%m%d'),'-',r.shift_id,':',r.user_id),
       r.work_date,r.shift_name,r.starts_at,r.ends_at,r.in_at,r.out_at,r.outcome,
       IF(r.outcome='LATE',12,0),IF(r.outcome='EARLY',14,0),COALESCE(TIMESTAMPDIFF(MINUTE,r.in_at,r.out_at),0),
       NOW(),JSON_OBJECT('source','DEMO','batch','DEMO-DUTY-HIST-20261123-20261128'),'DEMO'
FROM punches r
WHERE r.ends_at > r.starts_at AND r.ends_at < UTC_TIMESTAMP() + INTERVAL 8 HOUR
  AND NOT EXISTS (
    SELECT 1 FROM emg_duty_attendance ex WHERE ex.deleted=0 AND ex.org_id=r.org_id AND ex.user_id=r.user_id
      AND ex.attendance_date=r.work_date AND (ex.scheduled_start=r.starts_at OR (ex.scheduled_start IS NULL AND ex.shift_name=r.shift_name))
  )
ON DUPLICATE KEY UPDATE attendance_id=emg_duty_attendance.attendance_id;

INSERT INTO emg_duty_attendance_sync_log(batch_no,source,total_count,success_count,failed_count,message)
SELECT 'DEMO-DUTY-HIST-20261123-20261128','DEMO',COUNT(*),COUNT(*),0,'按现有班组、班次初始化已结束的历史考勤；不修改排班'
FROM emg_duty_attendance WHERE data_source='DEMO' AND deleted=0 AND external_record_id LIKE 'DEMO-DUTY-HIST-%'
HAVING COUNT(*)>0
ON DUPLICATE KEY UPDATE sync_log_id=emg_duty_attendance_sync_log.sync_log_id;

INSERT INTO emg_duty_attendance_device
(org_id,device_no,device_type,location_type,location,dept_id,job_type,enabled_on,owner_id,enabled,data_source)
WITH owners AS (
    SELECT u.org_id,u.user_id,d.dept_id,ROW_NUMBER() OVER (PARTITION BY u.org_id ORDER BY u.user_id) AS choice
    FROM sys_user u JOIN sys_dept d ON d.dept_id=u.dept_id AND d.org_id=u.org_id AND d.deleted=0 AND d.status=1
    JOIN sys_org o ON o.org_id=u.org_id AND o.deleted=0 AND o.status=1
    WHERE u.deleted=0 AND u.status=1 AND EXISTS (
      SELECT 1 FROM emg_duty_group g WHERE g.org_id=u.org_id AND g.deleted=0 AND g.status=1
    )
), devices AS (
    SELECT '01' AS suffix, 'FACE' AS kind, 'DUTY_POINT' AS location_kind, '值班室入口' AS place
    UNION ALL SELECT '02','FINGERPRINT','OFFICE','办公区入口'
)
SELECT a.org_id,CONCAT('INIT-CLK-',a.org_id,'-',b.suffix),b.kind,b.location_kind,b.place,
       a.dept_id,'DUTY','2026-11-23',a.user_id,1,'DEMO'
FROM owners a CROSS JOIN devices b WHERE a.choice=1
ON DUPLICATE KEY UPDATE device_id=emg_duty_attendance_device.device_id;

INSERT INTO emg_duty_patrol_camera(org_id,camera_code,camera_name,point_name,video_source,playback_path,connection_status)
WITH cameras AS (
    SELECT '01' AS suffix, '道路主线摄像机' AS title, '道路主线巡查点' AS point_name, '/duty-media/patrol-training.mp4' AS play
    UNION ALL SELECT '02','收费广场摄像机','收费广场巡查点','/duty-media/patrol-training.mp4'
    UNION ALL SELECT '03','设备区摄像机','设备区巡查点',NULL
)
SELECT o.org_id,CONCAT('INIT-CAM-',o.org_id,'-',c.suffix),c.title,c.point_name,'DEMO',c.play,
       IF(c.play IS NULL,'OFFLINE','UNKNOWN')
FROM sys_org o CROSS JOIN cameras c WHERE o.status=1 AND o.deleted=0 AND EXISTS (
    SELECT 1 FROM emg_duty_group g WHERE g.org_id=o.org_id AND g.deleted=0 AND g.status=1
)
ON DUPLICATE KEY UPDATE camera_id=emg_duty_patrol_camera.camera_id;

COMMIT;

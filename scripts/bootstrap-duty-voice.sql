-- After Flyway V46. Insert historical events as pending intake. Never generate handling results.
START TRANSACTION;
INSERT INTO emg_duty_call
    (org_id, channel, call_time, contact_number, caller_name, duration_seconds, call_status, intake_mode, source_record_id)
WITH examples AS (
    SELECT '01' AS suffix, '2026-11-28 09:10:00' AS time_of_call, '8001' AS extension_no, '演练线路 A' AS caller, 72 AS duration
    UNION ALL SELECT '02','2026-11-29 10:20:00','8002','演练线路 B',48
    UNION ALL SELECT '03','2026-11-30 11:15:00','8001','演练线路 A',92
    UNION ALL SELECT '04','2026-11-30 11:30:00','8001','演练线路 A',61
    UNION ALL SELECT '05','2026-11-30 15:30:00',NULL,'演练线路（未提供号码）',17
)
SELECT o.org_id,'VOICE',e.time_of_call,e.extension_no,e.caller,e.duration,'WAITING','DEMO',
       CONCAT('INIT-VOICE-202611-',o.org_id,'-',e.suffix)
FROM sys_org o CROSS JOIN examples e
WHERE o.status=1 AND o.deleted=0 AND EXISTS (
    SELECT 1 FROM emg_duty_group g WHERE g.org_id=o.org_id AND g.deleted=0 AND g.status=1
)
ON DUPLICATE KEY UPDATE call_id=emg_duty_call.call_id;
COMMIT;

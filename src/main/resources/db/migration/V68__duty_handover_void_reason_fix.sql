-- 修正作废原因乱码：外部脚本调用时编码丢失，仅影响已产生的、原因为问号的作废记录。
UPDATE `emg_duty_handover_event`
SET `opinion` = '历史数据：交班人被错误记为管理员，作废后由白班值班长重新补交'
WHERE `action` = 'VOID' AND `opinion` LIKE '?%';

# V48 integration acceptance; all writes go to the isolated port/schema.
param([Parameter(Mandatory)][SecureString]$Password)
$ErrorActionPreference = 'Stop'
$port = 18080
$db = 'emergency_duty_verify_20261130'
$listener = Get-NetTCPConnection -State Listen -LocalPort $port | Select-Object -First 1
$proc = Get-CimInstance Win32_Process -Filter "ProcessId=$($listener.OwningProcess)"
if ($proc.CommandLine -notmatch 'emergency-duty-v\d+-test\.jar') { throw 'Isolation backend required' }
$conf = Get-Content (Join-Path $PSScriptRoot '../src/main/resources/application.yml') -Raw
$user = $env:EMERGENCY_DB_USERNAME; if (!$user) { $user = [regex]::Match($conf, '\$\{EMERGENCY_DB_USERNAME:([^}]+)\}').Groups[1].Value }
$oldPwd = $env:MYSQL_PWD
$env:MYSQL_PWD = $env:EMERGENCY_DB_PASSWORD; if (!$env:MYSQL_PWD) { $env:MYSQL_PWD = [regex]::Match($conf, '\$\{EMERGENCY_DB_PASSWORD:([^}]+)\}').Groups[1].Value }
$mysql = 'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe'
function Sql($query) {
    $out = & $mysql -h 127.0.0.1 -u $user -N -B $db -e $query
    if ($LASTEXITCODE) { throw 'Isolation database query failed' }
    return $out
}
function Assert($condition, $message) { if (!$condition) { throw "FAILED: $message" }; Write-Host "PASS $message" }
function Api($path, $method = 'GET', $headers = @{}, $data = $null, [switch]$Reject) {
    $options = @{ Uri="http://127.0.0.1:$port$path"; Method=$method; Headers=$headers; SkipHttpErrorCheck=$true }
    if ($null -ne $data) { $options.ContentType='application/json'; $options.Body=$data | ConvertTo-Json -Compress }
    $reply = (Invoke-WebRequest @options).Content | ConvertFrom-Json
    if ($Reject -eq ($reply.status -eq '200')) { throw "Unexpected result $method ${path}: $($reply.msg)" }
    return $reply.data
}
function Login($name) {
    $session = Api '/sys/auth/login' 'POST' @{} @{ username=$name; password=([System.Net.NetworkCredential]::new('', $Password).Password) }
    return @{ Authorization="Bearer $($session.token)" }
}
function Scope($auth, $org, $children) {
    $session = Api '/sys/auth/switch-org' 'POST' $auth @{ orgId=$org; includeChildren=$children }
    return @{ Authorization="Bearer $($session.token)" }
}
function Rows($auth, $keyword, $all) { return (Api '/sys/audit/page' POST $auth @{ keyword=$keyword; includeArchived=$all }).records }
$tag = 'accept-' + [Guid]::NewGuid().ToString('N').Substring(0,12)
try {
    $admin = Login 'admin'
    $admin = Scope $admin 4 $false
    $leader = Login 'js_leader'
    $reg = Scope $admin 2 $true
    $policy = Api '/sys/audit/archive-policy' GET $admin
    Assert ($policy.enabled -and $policy.keepDays -eq 90 -and $policy.manualBatchSize -eq 500) 'archive policy returned'
    Api '/sys/audit/archive?beforeDays=1' POST $reg -Reject | Out-Null
    Write-Host 'PASS regulator archive refused'
    Sql "INSERT INTO sys_operation_log(org_id,module,action,object_id,change_content,create_time) VALUES (4,'test','test','${tag}-old','old-sensitive',NOW()-INTERVAL 100 DAY),(4,'test','test','${tag}-manual',NULL,NOW()-INTERVAL 2 DAY),(5,'test','test','${tag}-foreign',NULL,NOW()),(4,'test','test','${tag}-recent',NULL,NOW());" | Out-Null
    $auto = $null
    for ($i=0; $i -lt 20 -and !$auto; $i++) {
        Start-Sleep -Seconds 1
        $auto = Rows $admin "$tag-old" $true | Where-Object archiveMode -eq 'AUTO'
    }
    Assert ($auto.archived -eq 1 -and !$auto.changeContent) 'old log auto-archived; old raw body omitted'
    Assert (!(Rows $admin "$tag-old" $false)) 'default view hides archived logs'
    Assert (!(Rows $leader "$tag-foreign" $true)) 'leader does not see other organization logs'
    Assert ((Rows $leader "$tag-recent" $false).Count -eq 1) 'leader sees own organization recent log'
    Assert ((Api '/sys/audit/archive?beforeDays=1' POST $admin) -in (1..500)) 'manual archive returns actual count within 500'
    Assert ((Rows $admin "$tag-manual" $true).archiveMode -eq 'MANUAL') 'manual archive mode stored'
    Assert ((Rows $admin "$tag-old" $true).archivedAt -eq $auto.archivedAt) 'already archived rows retain initial archive information'
    $id = [long](Sql 'SELECT COALESCE(MAX(log_id),0) FROM sys_operation_log')
    Api '/sys/auth/login' POST @{} @{username='js_leader';password=$tag} -Reject | Out-Null
    Api '/sys/auth/login' POST @{} @{username=$tag;password=$tag} -Reject | Out-Null
    $unit = Scope $admin 4 $false
    Api "/emgDutySchedule?month=2026-11&trace=$tag" GET $unit | Out-Null
    Api '/emgDutyHandover/9223372036854775806/submit' POST $unit @{incomingLeaderId=1;notes=$tag} -Reject | Out-Null
    $readCount = Sql "SELECT COUNT(*) FROM sys_operation_log WHERE log_id>$id AND request_uri='/emgDutySchedule' AND result=1;"
    Assert ($readCount -ge 1) 'successful business read audited without query string'
    Assert ((Sql "SELECT COUNT(*) FROM sys_operation_log WHERE log_id>$id AND request_uri LIKE '/emgDutyHandover/%/submit' AND result=0;") -eq 1) 'failed business write audited'
    Assert ((Sql "SELECT COUNT(*) FROM sys_operation_log WHERE log_id>$id AND org_id=4 AND HEX(module)='E8AEA4E8AF81' AND result=0;") -eq 1) 'known failed login attributed to account organization'
    Assert ((Sql "SELECT COUNT(*) FROM sys_operation_log WHERE log_id>$id AND (change_content IS NOT NULL OR CONCAT_WS('|',request_uri,operator_name,summary,error_msg,object_label) LIKE '%$tag%');") -eq 0) 'no request body, query content, raw login input or password stored'
    $before = Sql "SELECT COUNT(*) FROM sys_operation_log WHERE request_uri LIKE '/sys/audit/%';"
    Rows $admin $tag $true | Out-Null
    Assert ((Sql "SELECT COUNT(*) FROM sys_operation_log WHERE request_uri LIKE '/sys/audit/%';") -eq $before) 'audit queries do not recursively audit themselves'
} finally { $env:MYSQL_PWD = $oldPwd }




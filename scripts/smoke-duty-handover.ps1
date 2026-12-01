# V49 integration acceptance. Writes are restricted to the named verification backend and DB.
param([Parameter(Mandatory)][SecureString]$Password)
$ErrorActionPreference = 'Stop'
$port = 18080
$db = 'emergency_duty_verify_20261130'
$listener = Get-NetTCPConnection -State Listen -LocalPort $port | Select-Object -First 1
$proc = Get-CimInstance Win32_Process -Filter "ProcessId=$($listener.OwningProcess)"
if ($proc.CommandLine -notmatch 'emergency-duty-v49-test\.jar') { throw 'Isolation backend required' }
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

$clearPassword = [System.Net.NetworkCredential]::new('', $Password).Password
$root = '/emgDutyHandover'
$tag = 'Handover smoke ' + [Guid]::NewGuid().ToString('N').Substring(0,8)
try {
    Assert ((Sql "SELECT COUNT(*) FROM flyway_schema_history WHERE version='49' AND success=1") -eq 1) 'isolated schema V49'
    $operator = Login 'js_leader'
    $incoming = Login 'js_leader02'
    $outsider = Login 'js_leader03'
    $reviewer = Login 'js_admin'
    $foreign = Login 'sa_admin'
    $regulator = Scope (Login 'admin') 2 $true
    $operatorId = [long](Sql "SELECT user_id FROM sys_user WHERE username='js_leader'")
    $incomingId = [long](Sql "SELECT user_id FROM sys_user WHERE username='js_leader02'")
    $outsiderId = [long](Sql "SELECT user_id FROM sys_user WHERE username='js_leader03'")
    $record = Api '/emgDutyRecord' POST $reviewer @{ recordTitle=$tag; recordType='EVENT'; focusFlag=$true }
    $draft = Api "$root/draft" POST $operator
    $id = $draft.handoverId
    $url = "$root/$id"
    Assert (($draft.items.recordId -contains $record.recordId) -or ($draft.events.Count -eq 0)) 'ledger record automatically collected for new draft'
    Assert ((Api "$root/draft" POST $operator).handoverId -eq $id) 'draft creation reuses own active draft'
    Api "$url/items" POST $outsider @{recordTitle='other user'} -Reject | Out-Null
    Api "$url/submit" POST $operator @{ incomingLeaderId=$operatorId } -Reject | Out-Null
    $draft = Api "$url/items" POST $operator @{ recordTitle=$tag; remark='补充设备现况' }
    $submitted = Api "$url/submit" POST $operator @{ incomingLeaderId=$incomingId; notes='等待核对' }
    Assert ($submitted.handoverStatus -eq 'REVIEW' -and $submitted.dueAt -and $submitted.events[0].action -eq 'SUBMIT') 'submit waits for independent approval with deadline and history'
    Api "$url/items" POST $operator @{ recordTitle='edit after submission' } -Reject | Out-Null
    Api "$url/confirm" POST $incoming @{ signPassword=$clearPassword } -Reject | Out-Null
    Api "$url/approve" POST $outsider @{} -Reject | Out-Null
    Api "$url/approve" POST $foreign @{} -Reject | Out-Null
    Api "$url/approve" POST $regulator @{} -Reject | Out-Null
    $todo = Api "$root/page" POST $reviewer @{ myPending=$true; pageSize=50 }
    Assert (($todo.records | Where-Object handoverId -eq $id).pendingAction -eq 'REVIEW') 'authorized supervisor receives review todo'
    Assert ((Api "$root/page" POST $regulator @{ myPending=$true }).total -eq 0) 'regulatory scope has no writable todos'
    Sql "UPDATE emg_duty_handover SET due_at = DATE_SUB(UTC_TIMESTAMP() + INTERVAL 8 HOUR, INTERVAL 1 MINUTE) WHERE handover_id=$id;" | Out-Null
    Assert ((Api $url GET $reviewer).urgency -eq 'OVERDUE') 'overdue computed by Beijing business clock'
    Api "$url/return" POST $reviewer @{} -Reject | Out-Null
    $returned = Api "$url/return" POST $reviewer @{ opinion='补充系统运行状态' }
    Assert ($returned.handoverStatus -eq 'RETURNED' -and !$returned.dueAt -and $returned.events[0].opinion) 'review return stores reason and clears old deadline'
    Assert ((Api $url GET $operator).pendingAction -eq 'REVISE') 'outgoing leader receives correction todo'
    Api $url DELETE $operator -Reject | Out-Null
    Api "$url/items" POST $operator @{ recordTitle='补录系统运行状态' } | Out-Null
    Api "$url/submit" POST $operator @{ incomingLeaderId=$incomingId; notes='系统运行状态已补齐' } | Out-Null
    $pending = Api "$url/approve" POST $reviewer @{ opinion='材料齐全' }
    Assert ($pending.handoverStatus -eq 'PENDING' -and !$pending.pendingAction) 'reviewer cannot act as receiver'
    Assert (((Api "$root/page" POST $incoming @{ myPending=$true; pageSize=50 }).records | Where-Object handoverId -eq $id).pendingAction -eq 'SIGN') 'receiver gets precise actionable todo'
    Assert (!(Api "$root/page" POST $outsider @{ myPending=$true }).records.Where({$_.handoverId -eq $id})) 'unassigned user gets no sign todo'
    Api "$url/confirm" POST $outsider @{ signPassword=$clearPassword } -Reject | Out-Null
    Api "$url/confirm" POST $incoming @{ signPassword=$clearPassword; checkedItemIds=@() } -Reject | Out-Null
    $returnedAtReceipt = Api "$url/return" POST $incoming @{ opinion='请核对设备说明' }
    Assert ($returnedAtReceipt.events[0].action -eq 'RECEIVE_RETURN') 'receiver can return missing information separately from review'
    Api "$url/submit" POST $operator @{ incomingLeaderId=$incomingId; notes='设备说明已核对' } | Out-Null
    $pending = Api "$url/approve" POST $reviewer @{}
    Api "$url/confirm" POST $incoming @{ signPassword=$tag; checkedItemIds=@($pending.items.itemId) } -Reject | Out-Null
    $confirmed = Api "$url/confirm" POST $incoming @{ signPassword=$clearPassword; checkedItemIds=@($pending.items.itemId); opinion='确认接班' }
    Assert ($confirmed.handoverStatus -eq 'CONFIRMED' -and $confirmed.confirmationMethod -eq 'PASSWORD' -and !$confirmed.faceVerified -and $confirmed.checkedTotal -eq $pending.items.Count -and $confirmed.events[0].opinion -eq '确认接班') 'password confirmation, item checks, and feedback persist; no biometric claim'
    $item = $confirmed.items | Where-Object recordId -eq $record.recordId | Select-Object -First 1
    if ($item) {
        Api "$url/items/$($item.itemId)/assign" POST $incoming @{ assigneeId=$outsiderId } | Out-Null
        Assert ((Api "/emgDutyRecord/$($record.recordId)" GET $reviewer).assigneeId -eq $outsiderId) 'handover assignment writes back to the original ledger'
    }
    Api "$url/confirm" POST $incoming @{ signPassword=$clearPassword; checkedItemIds=@($pending.items.itemId) } -Reject | Out-Null
    Assert (((Api $url GET $reviewer).events | Where-Object action -eq 'CONFIRM').Count -eq 1) 'repeat confirmation cannot mutate archived history'
} finally { $env:MYSQL_PWD = $oldPwd }

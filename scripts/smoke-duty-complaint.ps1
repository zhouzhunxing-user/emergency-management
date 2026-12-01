# Requires PowerShell 7. Writes test data to the isolated acceptance backend only.
param([Parameter(Mandatory)][SecureString]$Password, [int]$Port = 18080)
$ErrorActionPreference = 'Stop'
if ($Port -ne 18080) { throw 'Only run against the isolated backend on port 18080.' }
$base = "http://127.0.0.1:$Port"
$apiPassword = [System.Net.NetworkCredential]::new('', $Password).Password
function Api($path, $method = 'GET', $headers = @{}, $body = $null, [switch]$Reject, [int]$ExpectedHttp = 0) {
    $options = @{ Uri = "$base$path"; Method = $method; Headers = $headers; SkipHttpErrorCheck = $true }
    if ($null -ne $body) {
        $options.ContentType = 'application/json; charset=utf-8'
        $options.Body = $body | ConvertTo-Json -Depth 8 -Compress
    }
    $response = Invoke-WebRequest @options
    $json = $response.Content | ConvertFrom-Json
    $ok = $response.StatusCode -eq 200 -and $json.status -eq '200'
    if ($ExpectedHttp -and $response.StatusCode -ne $ExpectedHttp) { throw "Unexpected response status for $path" }
    if ($Reject) {
        if ($ok) { throw "Unexpected success: $method $path" }
        Write-Host "PASS rejects $method $path"
        return
    }
    if (!$ok) { throw "Failed $method ${path}: $($response.StatusCode) $($json.msg)" }
    return $json.data
}
function Login($name) {
    $s = Api '/sys/auth/login' 'POST' @{} @{ username = $name; password = $apiPassword }
    return @{ Authorization = "Bearer $($s.token)" }
}
function Org($headers, $orgId, $children) {
    $s = Api '/sys/auth/switch-org' 'POST' $headers @{ orgId = $orgId; includeChildren = $children }
    return @{ Authorization = "Bearer $($s.token)" }
}
function Assert($value, $label) {
    if (!$value) { throw "Assertion failed: $label" }
    Write-Host "PASS $label"
}
function Track($code) { Api '/open/complaints/progress' 'POST' @{} @{ code = $code } }

$admin = Login 'admin'
$leader = Login 'js_leader'
$worker = Login 'js_operator'
$otherWorker = Login 'js_o02'
$foreign = Org $admin 5 $false
$supervisor = Org $admin 2 $true
$path = '/emgDutyComplaint'
$workerId = (Api '/sys/auth/userinfo' 'GET' $worker).user.userId
$candidates = @(Api "$path/candidates" 'GET' $leader)
Assert ($workerId -in $candidates.userId) 'dispatcher sees an eligible same-org user'
$order = 'QA-COMPLAINT-' + [Guid]::NewGuid().ToString('N')
$time = [TimeZoneInfo]::ConvertTimeBySystemTimeZoneId([DateTime]::UtcNow, 'China Standard Time')
$payload = @{
    channel = 'CUSTOMER'; callTime = $time.AddMinutes(-3).ToString('yyyy-MM-dd HH:mm:ss');
    callerName = '验收来电'; contactNumber = '000000'; workOrderNo = $order;
    registration = @{ eventCategory = 'COMPLAINT'; callSummary = '验收：服务区无障碍设施故障'; focusFlag = $false }
}
$record = Api '/emgDutyCall/manual' 'POST' $worker $payload
$result = Api "${path}/list?keyword=$order" 'GET' $leader
Assert ($result.total -eq 1 -and $result.records[0].recordId -eq $record.recordId) 'intake generates one linked ticket and ledger record'
$ticket = $result.records[0]; $detailPath = "$path/$($ticket.complaintId)"; $actions = "$detailPath/actions"
Api '/emgDutyCall/manual' 'POST' $worker $payload -Reject
$calls = Api "/emgDutyCall/list?channel=CUSTOMER&date=$($time.ToString('yyyy-MM-dd'))&keyword=$order" 'GET' $worker
Assert ($calls.total -eq 1) 'duplicate external order rolls back the duplicate call and related writes'
Api $detailPath 'GET' $foreign -Reject
Assert ((Api $detailPath 'GET' $supervisor).ticket.orgId -eq 4) 'parent can inspect the ticket'
Api $actions 'POST' $supervisor @{action='ASSIGN';version=0;assigneeId=$workerId} -Reject
Api $actions 'POST' $worker @{action='ASSIGN';version=0;assigneeId=$workerId} -Reject
$foreignId = (Api '/sys/auth/userinfo' 'GET' $admin).user.userId
Api $actions 'POST' $leader @{action='ASSIGN';version=0;assigneeId=$foreignId} -Reject
$lookup = (Api $actions 'POST' $leader @{action='ISSUE_LOOKUP';version=0}).lookupCode
Assert ((Track $lookup).status -eq 'ACCEPTED') 'public lookup works before assignment'
$null = Api $actions 'POST' $leader @{action='ASSIGN';version=1;assigneeId=$workerId}
Api $actions 'POST' $worker @{action='START';version=1} -Reject
Api $actions 'POST' $otherWorker @{action='START';version=2} -Reject
$null = Api $actions 'POST' $worker @{action='START';version=2}
$null = Api $actions 'POST' $worker @{action='PROGRESS';version=3;note='已联系维护人员排查'}
$null = Api $actions 'POST' $worker @{action='RESOLVE';version=4;note='内部验收纪要'}
$before = Track $lookup
Assert ($before.status -eq 'RESOLVED' -and !$before.publicFeedback) 'internal resolution is not published automatically'
Api $actions 'POST' $leader @{action='FEEDBACK';version=5;publicFeedback='   '} -Reject
$null = Api $actions 'POST' $leader @{action='FEEDBACK';version=5;publicFeedback='设施已修复，可正常使用'}
$after = Track $lookup
Assert ($after.status -eq 'CLOSED' -and $after.publicFeedback -eq '设施已修复，可正常使用') 'published result closes the workflow'
Assert (@($after.PSObject.Properties.Name).Count -eq 3) 'public result has only permitted fields'
$newLookup = (Api $actions 'POST' $leader @{action='ISSUE_LOOKUP';version=6}).lookupCode
Api '/open/complaints/progress' 'POST' @{} @{code=$lookup} -Reject
Assert ((Track $newLookup).status -eq 'CLOSED') 'reissued code works and old code is revoked'
$detail = Api $detailPath 'GET' $leader
Assert ($detail.timeline.Count -eq 8 -and $detail.ticket.resolution -eq '内部验收纪要') 'timeline includes every confirmed action and internal resolution'
Assert (($detail | ConvertTo-Json -Depth 8) -notmatch [regex]::Escape($newLookup)) 'query secret never returned in the internal detail'

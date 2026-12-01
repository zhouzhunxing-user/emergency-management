# Requires PowerShell 7 and V47; isolated DB only. Uses existing 京石 accounts and creates labeled acceptance fixtures.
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
    if ($ExpectedHttp -and $response.StatusCode -ne $ExpectedHttp) { throw "Unexpected response status for ${path}: $($response.StatusCode) $($json.msg)" }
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
$admin = Login 'admin'
$local = Org $admin 4 $false
$regulator = Org $admin 2 $true
$foreign = Org $admin 5 $false
$worker = Login 'js_operator'
$target = '/emgDutySchedule'
$shiftPath = '/emgDutyConfig/shifts'
$applicationPath = '/emgDutyAttendance/applications'
$tag = '隔离验收-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
$people = Api "$target/member-candidates" 'GET' $local
$workerId = ($people | Where-Object username -eq 'js_operator').userId
$a = ($people | Where-Object username -eq 'js_leader').userId
$b = ($people | Where-Object username -eq 'js_o02').userId
Assert ($workerId -and $a -and $b) 'reuses existing in-organization staff'

# Choose an unused pair of months; never regenerate a pre-existing schedule.
$month = $null
foreach ($year in 2031..2045) {
    $left = "${year}-05"; $right = "${year}-06"
    if ($null -eq (Api "${target}?month=$left" 'GET' $local) -and $null -eq (Api "${target}?month=$right" 'GET' $local)) {
        $month = $left; $adj = $right; break
    }
}
Assert $month 'unused isolation months found'
function AddGroup($suffix, $leader, $members) {
    $name = "$tag-$suffix"
    Api "$target/groups" 'POST' $local @{groupName=$name; leaderId=$leader; memberIds=@($members);status=1} | Out-Null
    return (Api "$target/groups" 'GET' $local | Where-Object groupName -eq $name)
}
function AddShift($suffix, $start, $end, $cross) {
    $name = "$tag-$suffix"
    Api $shiftPath 'POST' $local @{shiftName=$name; startTime=$start; endTime=$end; crossDay=$cross;status=1} | Out-Null
    return (Api $shiftPath 'GET' $local | Where-Object shiftName -eq $name)
}
function Generate($m, $group, $shift) {
    Api "$target/generate" 'POST' $local @{scheduleMonth=$m;shiftIds=@($shift.shiftId);groupIds=@($group.groupId);daysPerTurn=0;direction='FORWARD';startGroupId=$group.groupId;startShiftId=$shift.shiftId}
}
function ReadSchedule($m) { Api "${target}?month=$m" 'GET' $local }
$leftTeam = AddGroup '夜班组' $a @($a,$workerId)
$rightTeam = AddGroup '早班组' $b @($b,$workerId)
$replacement = AddGroup '替换组' $b @($b)
$night = AddShift '夜班' '22:00:00' '08:00:00' 1
$morning = AddShift '早班' '07:00:00' '15:00:00' 0
$leftDraft = Generate $month $leftTeam $night
Assert (!$leftDraft.published -and $leftDraft.requiredSlots -eq 31 -and $leftDraft.issues.Count -eq 0) 'valid full draft coverage'
Api "$target/$($leftDraft.scheduleId)/publish" 'POST' $local | Out-Null
$draft = Generate $adj $rightTeam $morning
$issue = $draft.issues | Where-Object code -eq 'TIME_OVERLAP'
Assert ($issue.Count -eq 1 -and $issue.dutyDate -eq "$adj-01" -and $issue.relatedDutyDate -eq "$month-31") 'published adjacent overnight slot conflicts and has both dates'
Api "$target/$($draft.scheduleId)/publish" 'POST' $local -Reject
Api "$target/$($draft.scheduleId)/publish" 'POST' $foreign -Reject
Api "$target/$($draft.scheduleId)/publish" 'POST' $regulator -Reject
Api "$target/$($draft.scheduleId)/publish" 'POST' $worker -Reject
$body = @{scheduleId=$draft.scheduleId;dutyDate="$adj-01";shiftId=$morning.shiftId;groupId=$replacement.groupId}
$draft = Api "$target/cell" 'PUT' $local $body
Assert ($draft.issues.Count -eq 0) 'existing cell adjustment closes cross-month conflict'

$reason = "$tag-请假意见不得泄露"
$leaveId = Api $applicationPath 'POST' $worker @{type='LEAVE';startTime="${adj}-02T10:00:00";endTime="${adj}-02T11:00:00";reason=$reason}
Assert ((ReadSchedule $adj).issues.Count -eq 0) 'pending leave does not block'
Api "$applicationPath/$leaveId/review" 'POST' $local @{decision='APPROVED'} | Out-Null
Api "$target/$($draft.scheduleId)/publish" 'POST' $local -Reject
$draft = ReadSchedule $adj
$issue = $draft.issues | Where-Object code -eq 'APPROVED_LEAVE'
Assert ($issue.Count -eq 1 -and $issue.dutyDate -eq "$adj-02" -and !$issue.detail.Contains($reason)) 'approved leave is rechecked server side without exposing the reason'
if ($env:DUTY_SCHEDULE_HOLD_FOR_UI -eq '1') {
    Write-Host "UI fixture prepared for month $adj; check and replace the second-day morning cell with $($replacement.groupName)."
    return
}
$body.dutyDate = "$adj-02"
$draft = Api "$target/cell" 'PUT' $local $body
Assert ($draft.issues.Count -eq 0) 'leave blocker cleared by adjustment'
$shiftUpdate = @{shiftId=$morning.shiftId;shiftName=$morning.shiftName;startTime=$morning.startTime;endTime=$morning.endTime;crossDay=0;status=0}
Api $shiftPath 'PUT' $local $shiftUpdate | Out-Null
$draft = ReadSchedule $adj
Assert ($draft.shiftIds -contains $morning.shiftId -and $draft.issues.Count -eq 1 -and $draft.issues[0].code -eq 'INVALID_SHIFT') 'disabled referenced shift survives and blocks draft'
Api "$target/$($draft.scheduleId)/publish" 'POST' $local -Reject
$shiftUpdate.status = 1
Api $shiftPath 'PUT' $local $shiftUpdate | Out-Null
Api "$target/$($draft.scheduleId)/publish" 'POST' $local | Out-Null
$after = ReadSchedule $adj
Assert ($after.published -and $after.issues.Count -eq 0) 'valid adjusted schedule persisted as published'
Api "$target/cell" 'PUT' $local $body -Reject

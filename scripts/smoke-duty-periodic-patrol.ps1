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
$creator = Org $admin 4 $false
$leader = Login 'js_leader'
$worker = Login 'js_operator'
$other = Org $admin 5 $false
$parent = Org $admin 2 $true
$basePlan = '/emgDutyConfig/patrol-plans'
$cameras = @(Api "$basePlan/cameras" 'GET' $creator)
$foreignCamera = @(Api "$basePlan/cameras" 'GET' $other)[0]
$owner = (Api '/sys/auth/userinfo' 'GET' $worker).user.userId
$now = [TimeZoneInfo]::ConvertTimeBySystemTimeZoneId([DateTimeOffset]::UtcNow, 'China Standard Time')
$today = $now.ToString('yyyy-MM-dd')
$plans = @(Api $basePlan 'GET' $creator)
$used = @($plans | Where-Object { $_.plan.ownerId -eq $owner -and $_.plan.enabled } | ForEach-Object { $_.plan.planAt })
$slots = @($now.AddMinutes(-1).ToString('HH:mm'), '00:00', '00:01', '00:02', '00:03', '00:04')
$at = $slots | Where-Object { $_ -notin $used -and $_ -le $now.ToString('HH:mm') } | Select-Object -First 1
if (!$at) { throw 'No test time slot; retry after midnight.' }
$payload = @{planName = "周期巡查验收 $([guid]::NewGuid().ToString('N').Substring(0,8))"; cameraId = $foreignCamera.id;
  checklist = "画质检查`n交通检查"; ownerId = $owner; frequency = 'DAILY'; planAt = $at; startsOn = $today; enabled = $true }
Api $basePlan 'POST' $creator $payload -Reject
Api $basePlan 'POST' $parent $payload -Reject
$payload.cameraId = ($cameras | Where-Object { $_.name -eq '道路主线摄像机' }).id
Assert ($null -ne $payload.cameraId) 'local seeded video point available'
$planId = Api $basePlan 'POST' $creator $payload
try {
    Api $basePlan 'POST' $creator $payload -Reject
    $payload.frequency = 'WEEKLY'; $payload.weekday = if ([int]$now.DayOfWeek -eq 0) { 7 } else { [int]$now.DayOfWeek }
    Api $basePlan 'POST' $creator $payload -Reject
    $list = "/emgDutyPatrol/list?date=$today"
    $deadline = [DateTime]::UtcNow.AddSeconds(100)
    do {
        $tasks = @(Api $list 'GET' $creator | Where-Object planName -eq $payload.planName)
        if ($tasks.Count -eq 0) { Start-Sleep -Seconds 2 }
    } until ($tasks.Count -gt 0 -or [DateTime]::UtcNow -gt $deadline)
    Assert ($tasks.Count -eq 1) 'scheduler creates one occurrence'
    $task = $tasks[0]; $url = "/emgDutyPatrol/$($task.taskId)"
    Assert ($task.planReviewStatus -eq 'PENDING' -and !$task.executable -and $task.videoSource -eq 'DEMO' `
        -and $task.playbackPath -eq '/duty-media/patrol-training.mp4' -and $task.checklist.Count -eq 2) 'workflow starts with pending approval and video/checklist snapshot'
    $reviews = @(Api "$url/reviews" 'GET' $worker)
    Assert ($reviews.Count -eq 1 -and $reviews[0].action -eq 'SUBMIT' -and $reviews[0].actorName -eq '系统调度') 'transactional scheduling audit entry'
    Api "$url/complete" 'POST' $worker @{ checkedItems = @(0,1); videoQuality = 'CLEAR' } -Reject
    Api "$url/review" 'POST' $worker @{ action = 'APPROVED' } -Reject
    Api "$url/review" 'POST' $parent @{ action = 'APPROVED' } -Reject
    $payload.planName += '（后续实例）'; $payload.enabled = $false; $payload.frequency = 'DAILY'; $payload.Remove('weekday')
    $payload.cameraId = $null; $payload.pointName = '旧实例保留视频，新实例改为现场'
    $null = Api "$basePlan/$planId" 'PUT' $creator $payload
    $stored = @(Api $basePlan 'GET' $creator | Where-Object {$_.plan.planId -eq $planId})[0].plan
    Assert (!$stored.cameraId -and !$stored.enabled) 'video plan can be switched to field and disabled'
    $approved = Api "$url/review" 'POST' $leader @{ action = 'APPROVED'; remark = '确认视频计划' }
    Assert ($approved.planReviewStatus -eq 'APPROVED' -and $approved.cameraCode -eq $task.cameraCode) 'approved occurrence retains video after plan change'
    $completed = Api "$url/complete" 'POST' $worker @{ checkedItems = @(0,1); videoQuality = 'CLEAR'; executionNote = '样片演练，无实时路况' }
    Assert ($completed.taskStatus -eq 'NORMAL' -and $completed.videoQuality -eq 'CLEAR') 'assignee records approved video occurrence'
} finally {
    $payload.enabled = $false; $payload.frequency = 'DAILY'; $payload.Remove('weekday')
    $null = Api "$basePlan/$planId" 'PUT' $creator $payload
}

# Requires PowerShell 7. Uses V46 and bootstrap-duty-voice.sql in the isolated acceptance backend.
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
$parent = Org $admin 2 $true
$parentOnly = Org $admin 2 $false
$stats = '/emgDutyCall/voice-stats?date=2026-11-01&endDate=2026-11-30'
Api "$stats&granularity=HOUR" 'GET' $local -Reject
Api '/emgDutyCall/voice-stats?date=2026-11-30&endDate=2026-11-01' 'GET' $local -Reject
Api '/emgDutyCall/voice-stats?date=2023-01-01&endDate=2027-12-31&granularity=YEAR&byNumber=true' 'GET' $local -Reject
Api $stats 'GET' @{} -Reject
$days = (Api $stats 'GET' $local).records
$month = (Api "$stats&granularity=MONTH" 'GET' $local).records
$year = (Api '/emgDutyCall/voice-stats?date=2023-01-01&endDate=2027-12-31&granularity=YEAR' 'GET' $local).records | Where-Object periodStart -eq '2026-01-01'
Assert ($month.Count -eq 1 -and $month.periodStart -eq '2026-11-01' -and $month.demoCount -eq 5 -and $year.demoCount -eq 5 -and ($days | Measure-Object demoCount -Sum).Sum -eq 5) 'same initialized cohort groups by Beijing date, month and year'
Assert ($month.callCount -eq $month.waitingCount + $month.registeredCount -and $month.manualCount -le $month.registeredCount) 'registration and provenance counters'
$rows = Api "$stats&byNumber=true" 'GET' $local
$tiny = Api "$stats&byNumber=true&size=1" 'GET' $local
$next = Api "$stats&byNumber=true&size=1&page=2" 'GET' $local
Assert ($tiny.total -eq $rows.total -and $tiny.total -gt 1 -and $tiny.records.Count -eq 1 -and $next.records.Count -eq 1 -and ($tiny.records | ConvertTo-Json -Compress) -ne ($next.records | ConvertTo-Json -Compress)) 'paginated groups do not truncate underlying aggregates'
$exact = (Api "$stats&granularity=MONTH&contactNumber=8001" 'GET' $local).records
$details = Api '/emgDutyCall/list?channel=VOICE&date=2026-11-01&endDate=2026-11-30&contactNumber=8001' 'GET' $local
Assert ($exact.demoCount -eq 3 -and $details.total -eq $exact.callCount -and !($details.records | Where-Object contactNumber -ne '8001')) 'exact-number drilldown matches aggregation'
$nullGroup = $rows.records | Where-Object {$_.periodStart -eq '2026-11-30' -and !$_.contactNumber}
$nullCalls = Api '/emgDutyCall/list?channel=VOICE&date=2026-11-30&missingNumber=true' 'GET' $local
Assert ($nullGroup.demoCount -eq 1 -and $nullCalls.total -eq $nullGroup.callCount -and !($nullCalls.records | Where-Object contactNumber)) 'missing numbers remain distinct and drillable'
$rollup = (Api "$stats&granularity=MONTH" 'GET' $parent).records[0]
$own = (Api "$stats&granularity=MONTH" 'GET' $parentOnly).records[0]
Assert ($rollup.demoCount -gt $own.demoCount -and $own.demoCount -eq 5) 'regulatory view aggregates only allowed descendants'
$foreignId = @( (Api '/emgDutyCall/list?channel=VOICE&date=2026-11-30&contactNumber=8001' 'GET' (Org $admin 5 $false)).records | Where-Object callStatus -eq 'WAITING')[0].callId
Assert ($foreignId -gt 0) 'foreign pending call fixture available'
Api "/emgDutyCall/$foreignId/register" 'POST' $local @{callSummary='隔离验收';eventCategory='OTHER'} -Reject
Api "/emgDutyCall/$foreignId/register" 'POST' $parent @{callSummary='隔离验收';eventCategory='OTHER'} -Reject

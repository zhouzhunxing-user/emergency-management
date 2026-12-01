#requires -Version 7.0
# The database assertions and API mutations below are restricted to the local verification instance.
param([Parameter(Mandatory)][SecureString]$Password)
$ErrorActionPreference = 'Stop'
$db = 'emergency_duty_verify_20261130'
$port = 18080
$listener = Get-NetTCPConnection -State Listen -LocalPort $port | Select-Object -First 1
$process = Get-CimInstance Win32_Process -Filter "ProcessId=$($listener.OwningProcess)"
if ($process.CommandLine -notmatch 'emergency-duty-v50-test\.jar' -or $process.CommandLine -notmatch 'server.port=18080') { throw 'Isolated V50 verification backend required' }
$verifyLog = Join-Path $env:TEMP 'emergency-duty-v50.out.log'
if (!(Select-String -LiteralPath $verifyLog -SimpleMatch "schema ``$db``" -Quiet)) { throw 'The isolation schema could not be confirmed' }
$conf = Get-Content (Join-Path $PSScriptRoot '../src/main/resources/application.yml') -Raw
$user = $env:EMERGENCY_DB_USERNAME; if (!$user) { $user = [regex]::Match($conf, '\$\{EMERGENCY_DB_USERNAME:([^}]+)\}').Groups[1].Value }
$oldPwd = $env:MYSQL_PWD
$env:MYSQL_PWD = $env:EMERGENCY_DB_PASSWORD; if (!$env:MYSQL_PWD) { $env:MYSQL_PWD = [regex]::Match($conf, '\$\{EMERGENCY_DB_PASSWORD:([^}]+)\}').Groups[1].Value }
$mysql = 'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe'
$sqlArgs = @('-h','127.0.0.1','-u',$user,'--default-character-set=utf8mb4','-N','-B',$db)
$root = '/emgDutyDirectory'
function Sql($query) { $out = & $mysql @sqlArgs -e $query; if ($LASTEXITCODE) { throw 'SQL assertion failed' }; return $out }
function Assert($condition, $message) { if (!$condition) { throw "FAILED: $message" }; Write-Host "PASS $message" }
function Http($path, $method = 'GET', $headers = @{}, $body = $null) {
    $args = @{ Uri="http://127.0.0.1:$port$path"; Method=$method; Headers=$headers; SkipHttpErrorCheck=$true }
    if ($null -ne $body) { $args.ContentType='application/json; charset=utf-8'; $args.Body=$body | ConvertTo-Json -Compress -Depth 6 }
    return Invoke-WebRequest @args
}
function Api($path, $method = 'GET', $headers = @{}, $body = $null, [switch]$Reject) {
    $reply = (Http $path $method $headers $body).Content | ConvertFrom-Json
    if ($Reject -eq ($reply.status -eq '200')) { throw "Unexpected result $method ${path}: $($reply.msg)" }
    return $reply.data
}
function Login($username) {
    $login = Api '/sys/auth/login' POST @{} @{ username=$username; password=([System.Net.NetworkCredential]::new('', $Password).Password) }
    return @{ Authorization="Bearer $($login.token)" }
}
try {
    Assert ((Sql "SELECT COUNT(*) FROM flyway_schema_history WHERE version='50' AND success=1") -eq 1) 'isolated V50 migration'
    $seed = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'bootstrap-duty-directory.sql') -Raw -Encoding UTF8
    $seed | & $mysql @sqlArgs; if ($LASTEXITCODE) { throw 'Initial seed failed' }
    $count = [int](Sql "SELECT COUNT(*) FROM emg_duty_contact WHERE data_source='DEMO'")
    $seed | & $mysql @sqlArgs; if ($LASTEXITCODE) { throw 'Repeat seed failed' }
    Assert ($count -gt 0 -and $count -eq [int](Sql "SELECT COUNT(*) FROM emg_duty_contact WHERE data_source='DEMO'")) "database seed repeated without duplicates ($count)"
    $owner = Login 'js_admin'
    $peer = Login 'js_leader'
    $foreign = Login 'sa_admin'
    $admin = Login 'admin'
    $regToken = (Api '/sys/auth/switch-org' POST $admin @{ orgId=2; includeChildren=$true }).token
    $reg = @{ Authorization="Bearer $regToken" }
    $ownOrg = [long](Sql "SELECT org_id FROM sys_user WHERE username='js_admin'")
    $ownId = [long](Sql "SELECT user_id FROM sys_user WHERE username='js_admin'")
    $foreignEmployee = Sql "SELECT external_employee_no FROM sys_user WHERE username='sa_admin'"
    $rows = Api "$root/employees?page=1&size=2" GET $owner
    $more = Api "$root/employees?page=2&size=2" GET $owner
    Assert ($rows.total -ge 3 -and $rows.records.Count -eq 2 -and $more.records[0].userId -ne $rows.records[0].userId -and @($rows.records | Where-Object orgId -ne $ownOrg).Count -eq 0) 'enterprise paging and local institution scope'
    Assert ((Api "$root/employees?keyword=$foreignEmployee" GET $owner).total -eq 0 -and (Api "$root/employees?keyword=$foreignEmployee" GET $foreign).total -ge 1) 'external employee number filter does not enumerate a foreign institution'
    Assert ((Api "$root/employees?size=100" GET $reg).total -gt $rows.total) 'regulatory role reads descendants'
    Api "$root/contacts" GET $reg -Reject | Out-Null
    $suffix = [string](Get-Random -Minimum 1000000 -Maximum 9999999)
    $phone = "+1202$suffix"
    $name = '=Directory smoke ' + $suffix
    $body = @{ displayName=$name; phone=$phone; category='Smoke'; remark='@checked, quoted' }
    Api "$root/contacts" POST $reg $body -Reject | Out-Null
    $c = Api "$root/contacts" POST $owner $body
    Assert ($c.phone -eq $phone -and $c.version -eq 0 -and $c.contactId -gt 0) 'personal create persists normalized fields'
    $key = [uri]::EscapeDataString($phone)
    Assert ((Api "$root/contacts?keyword=$key&category=Smoke" GET $owner).total -eq 1 -and (Api "$root/contacts?keyword=$key" GET $peer).total -eq 0 -and (Api "$root/contacts?keyword=$key" GET $foreign).total -eq 0) 'personal lists isolated by owner and organization'
    $detail = "$root/contacts/$($c.contactId)"
    Api "$detail`?version=0" PUT $peer $body -Reject | Out-Null
    Api "$detail`?version=0" DELETE $foreign -Reject | Out-Null
    Api "$root/contacts" POST $owner $body -Reject | Out-Null
    $body.remark = '@updated, quoted'
    $edited = Api "$detail`?version=0" PUT $owner $body
    Assert ($edited.version -eq 1 -and $edited.remark -eq $body.remark) 'valid edit increments optimistic version'
    Api "$detail`?version=0" PUT $owner $body -Reject | Out-Null
    Api "$detail`?version=0" DELETE $owner -Reject | Out-Null
    $other = @{ displayName='Batch smoke'; phone="+1203$suffix"; category='Smoke'; remark='' }
    Api "$root/contacts/import" POST $owner @{contacts=@($other,$body)} -Reject | Out-Null
    $otherKey = [uri]::EscapeDataString($other.phone)
    Assert ((Api "$root/contacts?keyword=$otherKey" GET $owner).total -eq 0) 'duplicate importer rolls back earlier rows'
    Assert ((Api "$root/contacts/import" POST $owner @{contacts=@($other)}) -eq 1) 'valid CSV batch retained by API'
    $response = Http "$root/contacts/export?keyword=$key" GET $owner
    Assert ($response.StatusCode -eq 200 -and $response.Content.Contains("'=$($name.Substring(1))") -and $response.Content.Contains("'$phone") -and $response.Content.Contains("'@updated, quoted") -and !$response.Content.Contains($other.phone)) 'filtered CSV protects spreadsheet formulas and + prefix'
    $latest = Api "$root/contacts?keyword=$otherKey" GET $owner
    Api "$root/contacts/$($latest.records[0].contactId)?version=0" DELETE $owner | Out-Null
    Api "$detail`?version=1" DELETE $owner | Out-Null
    Assert ((Api "$root/contacts?keyword=$key" GET $owner).total -eq 0) 'personal delete and subsequent query'
    $audit = [int](Sql "SELECT COUNT(*) FROM sys_operation_log WHERE operator_id=$ownId AND request_uri='/emgDutyDirectory/contacts/export' AND request_method='GET' AND create_time > NOW() - INTERVAL 1 MINUTE")
    Assert ($audit -gt 0) 'CSV export operation audited'
} finally { $env:MYSQL_PWD = $oldPwd }

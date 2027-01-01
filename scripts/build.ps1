# 一键构建 / 一键安装：日志固定落在 build-logs/，版本号默认由脚本按北京时间现算
#
#   powershell -File scripts\build.ps1                       # debug + release 都编译
#   powershell -File scripts\build.ps1 -Mode debug            # 只编译 debug
#   powershell -File scripts\build.ps1 -Mode release          # 只编译 release
#   powershell -File scripts\build.ps1 -Mode installDebug     # 编译 debug 并装到手机
#   powershell -File scripts\build.ps1 -Mode installRelease   # 编译 release 并装到手机
#   powershell -File scripts\build.ps1 -Mode both -Install    # 两个都编译，编译完顺带安装
#
# 版本号规则（重要）：
#   app/build.gradle 未收到 -PappVersionCode/-PappVersionName 时，versionCode = 当前秒级时间戳 - 1700000000，
#   versionName = 5.8.7.IMTV.<yyyyMMdd.HHmmss>，天然递增。
#   不要手写偏小的 versionCode（例如 97543758），否则低于手机上已装版本会被系统判定降级而拒装。
#
# 安装说明：
#   debug 包用 debug 签名、release 包用 local.properties 里的 release.jks 签名，两者不能互相覆盖。
#   手机上装的是 release 时，直接装 debug 会报 INSTALL_FAILED_UPDATE_INCOMPATIBLE；加 -Replace 可先卸载再装
#   （会清掉应用数据，收藏/历史/设置都会丢）。
#
param(
    [ValidateSet('debug', 'release', 'both', 'installDebug', 'installRelease')][string]$Mode = 'both',
    [string]$Task = '',
    [int]$VersionCode = 0,
    [string]$VersionName = '',
    [string]$Device = '',
    [switch]$Install,
    [switch]$Replace,
    [switch]$Tail
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$logDir = Join-Path $root 'build-logs'
New-Item -ItemType Directory -Force -Path $logDir | Out-Null
$gradlew = Join-Path $root 'gradlew.bat'

# ---- adb 定位：优先 local.properties 的 sdk.dir，其次 PATH ----
function Resolve-Adb {
    $props = Join-Path $root 'local.properties'
    if (Test-Path $props) {
        $line = Select-String -Path $props -Pattern '^sdk\.dir=' | Select-Object -First 1
        if ($line) {
            $sdk = ($line.Line -split '=', 2)[1].Trim()
            $sdk = $sdk -replace '\\\\', '\' -replace '\\:', ':' -replace '\\$', ''
            $candidate = Join-Path $sdk 'platform-tools\adb.exe'
            if (Test-Path $candidate) { return $candidate }
        }
    }
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    return ''
}

function Resolve-Device([string]$adb) {
    # -Device 是可选的：传了就校验它真的连着，没传（或传了个不存在的名字）就自动取第一台已连接设备。
    # 以前脚本会把误传的值（例如被当成设备名的 "1"）直接交给 adb，导致 "device '1' not found" 而装不上。
    if (-not $adb) { return '' }
    $lines = @(& $adb devices | Select-Object -Skip 1 | Where-Object { $_ -match '\sdevice$' })
    $connected = @($lines | ForEach-Object { (($_ -split '\s+')[0]) })
    if ($Device) {
        if ($connected -contains $Device) { return $Device }
        Write-Warning ('指定的设备 "{0}" 未连接，改为使用已连接设备：{1}' -f $Device, ($connected -join ', '))
    }
    if ($connected.Count -gt 0) { return $connected[0] }
    return ''
}

function Get-InstalledVersionCode([string]$adb, [string]$serial, [string]$pkg) {
    if (-not $adb -or -not $serial) { return 0 }
    $out = & $adb -s $serial shell dumpsys package $pkg 2>$null | Select-String -Pattern 'versionCode=(\d+)' | Select-Object -First 1
    if ($out -and $out.Matches.Count -gt 0) { return [int]$out.Matches[0].Groups[1].Value }
    return 0
}

function Install-Apk([string]$adb, [string]$serial, $apk, [bool]$replace, [string]$pkg) {
    # 只返回布尔值，所有提示统一用 Write-Host，避免输出被调用方当成返回值吞掉
    $out = & $adb -s $serial install -r --no-streaming $apk.FullName 2>&1
    $out | ForEach-Object { Write-Host ('    ' + $_) }
    $text = ($out | Out-String)
    $ok = $text -match 'Success'
    if (-not $ok -and $replace -and ($text -match 'UPDATE_INCOMPATIBLE|signatures do not match')) {
        Write-Host '    signature mismatch, uninstalling then retrying (-Replace) ...'
        & $adb -s $serial uninstall $pkg | ForEach-Object { Write-Host ('    ' + $_) }
        $out = & $adb -s $serial install -r --no-streaming $apk.FullName 2>&1
        $out | ForEach-Object { Write-Host ('    ' + $_) }
        $text = ($out | Out-String)
        $ok = $text -match 'Success'
    }
    if (-not $ok -and ($text -match 'UPDATE_INCOMPATIBLE|signatures do not match')) {
        Write-Warning '签名不一致，无法覆盖安装：先在手机上卸载已装版本，或加 -Replace（会清掉应用数据）。'
    }
    if (-not $ok -and ($text -match 'VERSION_DOWNGRADE')) {
        Write-Warning '当前包 versionCode 低于已安装版本：用脚本默认版本号（不要手写 -VersionCode），或加 -Replace 卸载重装。'
    }
    if (-not $ok) { Write-Warning ('安装失败，adb 原始输出：' + $text.Trim()) }
    return $ok
}

# ---- 构建 / 产物校验辅助 ----
# 失败过一次的坑：release 在 processMobileReleaseResources 阶段偶发
#   AAPT2 aapt2-...-windows Daemon #0: Daemon startup failed
# 这时上一次成功构建的 output-metadata.json 还躺在原处，脚本会把旧 versionCode 当成本次结果，
# 随后拿旧 APK 去装、被系统判成降级。三处一起治：
#   ① 每次构建前删掉该变体的 output-metadata.json，失败就不会再有「假版本号」可读；
#   ② 命中 AAPT2 daemon 启动失败就杀掉残留 aapt2 进程重试一次（这个问题是偶发，重试即好）；
#   ③ 只有 exit=0 且产物确实比本次构建新，才认它是本次产物，否则不给装。
function Stop-StrayAapt2 {
    $procs = @(Get-Process aapt2 -ErrorAction SilentlyContinue)
    if ($procs.Count -eq 0) { return }
    foreach ($proc in $procs) {
        try {
            Stop-Process -Id $proc.Id -Force -ErrorAction Stop
            Write-Host ('    killed stray aapt2 pid {0}' -f $proc.Id)
        } catch {
            Write-Host ('    cannot kill aapt2 pid {0}: {1}' -f $proc.Id, $_.Exception.Message)
        }
    }
    Start-Sleep -Seconds 2
}

function Invoke-GradleBuild([string[]]$gradleArgs, [string]$log, [string]$err, [string]$outDir) {
    $meta = Join-Path $root ('app\build\outputs\apk\mobile\{0}\output-metadata.json' -f $outDir)
    # 先清掉旧元数据：构建失败时就不会再有旧 versionCode 冒充本次结果
    if (Test-Path $meta) { Remove-Item -LiteralPath $meta -Force -ErrorAction SilentlyContinue }
    $p = Start-Process -FilePath $gradlew -ArgumentList $gradleArgs -WorkingDirectory $root `
        -RedirectStandardOutput $log -RedirectStandardError $err -NoNewWindow -PassThru
    $p.WaitForExit()
    return $p.ExitCode
}

function Get-FailureSummary([string]$errPath) {
    if (-not (Test-Path $errPath)) { return '' }
    $lines = @(Get-Content -LiteralPath $errPath | Where-Object { $_.Trim() -ne '' -and $_ -notmatch '^\s*\* Try:' -and $_ -notmatch 'help\.gradle\.org' })
    return ($lines | Select-Object -First 8) -join [Environment]::NewLine
}

# ---- 模式解析 ----
$modes = switch ($Mode) {
    'debug' { @('debug') }
    'release' { @('release') }
    'both' { @('debug', 'release') }
    'installDebug' { @('debug') }
    'installRelease' { @('release') }
}
$doInstall = $Install -or $Mode -in @('installDebug', 'installRelease')

$adb = Resolve-Adb
$serial = Resolve-Device $adb
$installed = Get-InstalledVersionCode $adb $serial 'com.husir.mobile.video'
if ($VersionCode -gt 0 -and $installed -gt 0 -and $VersionCode -le $installed) {
    Write-Warning ('指定的 versionCode {0} 不大于手机已安装的 {1}，安装会被判定为降级。' -f $VersionCode, $installed)
}

$results = @()
$installFailed = $false

foreach ($m in $modes) {
    # PowerShell 变量名不区分大小写，局部变量不能叫 $task，否则会覆盖参数 $Task
    $gradleTask = if ($Task) { $Task } else { if ($m -eq 'debug') { ':app:assembleMobileDebug' } else { ':app:assembleMobileRelease' } }
    $outDir = if ($m -eq 'debug') { 'debug' } else { 'release' }
    $stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
    $log = Join-Path $logDir ('{0}_{1}.log' -f $m, $stamp)
    $err = Join-Path $logDir ('{0}_{1}.err.log' -f $m, $stamp)

    $buildCode = $VersionCode
    $buildName = $VersionName
    if ($buildCode -le 0) {
        $beijing = [DateTime]::UtcNow.AddHours(8)
        $buildCode = [int]([DateTimeOffset]::UtcNow.ToUnixTimeSeconds() - 1700000000)
        if (-not $buildName) { $buildName = '5.8.7.IMTV.' + $beijing.ToString('yyyyMMdd.HHmmss') }
    }

    $gradleArgs = @($gradleTask, '--console=plain', ('-PappVersionCode={0}' -f $buildCode))
    if ($buildName) { $gradleArgs += ('-PappVersionName={0}' -f $buildName) }

    Write-Output ('==> {0}  ({1})  code={2}' -f $gradleTask, $m, $buildCode)
    $begin = Get-Date
    $exit = Invoke-GradleBuild $gradleArgs $log $err $outDir
    $retried = $false
    $failure = if ($exit -ne 0) { Get-FailureSummary $err } else { '' }
    if ($exit -ne 0 -and $failure -match 'Daemon startup failed|AAPT2') {
        # AAPT2 daemon 偶发起不来：清掉残留进程后原地重试一次，版本号保持不变
        Write-Warning '    AAPT2 daemon 启动失败，清理残留进程后重试一次 ...'
        Stop-StrayAapt2
        $retryStamp = Get-Date -Format 'yyyyMMdd-HHmmss'
        $log = Join-Path $logDir ('{0}_{1}_retry.log' -f $m, $retryStamp)
        $err = Join-Path $logDir ('{0}_{1}_retry.err.log' -f $m, $retryStamp)
        $exit = Invoke-GradleBuild $gradleArgs $log $err $outDir
        $retried = $true
        $failure = if ($exit -ne 0) { Get-FailureSummary $err } else { '' }
    }
    $seconds = [int]((Get-Date) - $begin).TotalSeconds

    # 只认「编译成功 + 产物比本次构建新」的产物，避免把上次成功的旧包当成本次结果。
    # 纯编译任务（-Task 指定 compile/check 之类）本来就不产出安装包，不能拿产物门禁判它失败。
    $packTask = ($gradleTask -match 'assemble|package|bundle')
    $meta = Join-Path $root ('app\build\outputs\apk\mobile\{0}\output-metadata.json' -f $outDir)
    $code = 0; $vname = ''; $fresh = $false
    if ($packTask -and $exit -eq 0 -and (Test-Path $meta)) {
        $json = Get-Content -LiteralPath $meta -Raw | ConvertFrom-Json
        $code = [int]$json.elements[0].versionCode
        $vname = $json.elements[0].versionName
        $fresh = (Get-Item -LiteralPath $meta).LastWriteTime -ge $begin.AddSeconds(-5)
    }
    if ($packTask -and $exit -eq 0 -and -not $fresh) {
        Write-Warning ('    {0} 编译返回成功但产物元数据不是本次生成的，按失败处理。' -f $m)
        $exit = 2
    }
    if (-not $packTask -and $exit -eq 0) {
        Write-Output ('    仅执行编译任务 {0}，本次不产出安装包（要装机请用 -Mode debug/installDebug）' -f $gradleTask)
    }
    if ($exit -eq 0 -and $code -gt 0 -and $code -ne $buildCode) {
        Write-Warning ('    产物 versionCode {0} 与请求的 {1} 不一致，检查 -PappVersionCode 是否被 build.gradle 覆盖。' -f $code, $buildCode)
    }

    Write-Output ('    exit {0} in {1}s{2}  versionCode={3}  versionName={4}' -f $exit, $seconds, $(if ($retried) { ' (retried)' } else { '' }), $(if ($code -gt 0) { $code } else { '-' }), $(if ($vname) { $vname } else { '-' }))
    Write-Output ('    log  {0}' -f $log)
    if ($exit -ne 0 -and $failure) {
        Write-Output '    ---- build failed ----'
        $failure -split [Environment]::NewLine | ForEach-Object { '    | ' + $_ }
        Write-Output '    ---------------------'
    } elseif ($Tail -and (Test-Path $log)) {
        Get-Content -LiteralPath $log -Tail 6 | ForEach-Object { '    | ' + $_ }
    }

    $apkDir = Join-Path $root ('app\build\outputs\apk\mobile\{0}' -f $outDir)
    $apks = @()
    if ($exit -eq 0 -and $packTask) {
        # 只有本次产物才列出来；旧包（mtime 早于构建开始）不算数
        $apks = @(Get-ChildItem -Path $apkDir -Filter *.apk -ErrorAction SilentlyContinue |
            Where-Object { $_.LastWriteTime -ge $begin.AddSeconds(-5) } | Sort-Object Name)
        $apks | ForEach-Object { Write-Output ('    apk  {0}  {1:N2} MB' -f $_.Name, ($_.Length / 1MB)) }
    } elseif ($exit -ne 0) {
        Write-Output ('    apk  本次没有产出新包（目录里若有旧包，是上一次构建留下的，不要拿它装机）')
    }

    if ($exit -eq 0 -and $installed -gt 0 -and $code -gt 0 -and $code -le $installed) {
        Write-Warning ('{0} 的 versionCode {1} 不大于已安装的 {2}，装机会被拒绝。' -f $m, $code, $installed)
    }

    $results += [pscustomobject]@{ Mode = $m; Exit = $exit; Seconds = $seconds; Code = $code; Name = $vname; Apks = $apks }

    if ($doInstall -and $exit -eq 0 -and -not $packTask) {
        Write-Warning ' 指定的是纯编译任务，本次没有安装包可装，跳过安装。'
    }
    if ($doInstall -and $exit -eq 0 -and $packTask) {
        if (-not $adb) { Write-Warning ' 找不到 adb，跳过安装（检查 local.properties 的 sdk.dir 或 PATH）。' }
        elseif (-not $serial) { Write-Warning ' 没有已连接的设备，跳过安装。' }
        elseif ($installed -gt 0 -and $code -gt 0 -and $code -le $installed) {
            # 拿必然被拒的包去装只会得到一条 adb 报错，这里直接拦下来
            Write-Warning (' 跳过安装：本次 {0} 的 versionCode {1} 不大于手机上的 {2}。' -f $m, $code, $installed)
            Write-Warning ' 用脚本默认版本号（不要手写 -VersionCode）即可得到更大的号；非要装这个包就加 -Replace（卸载重装，应用数据会丢）。'
            $installFailed = $true
        } else {
            $apk = $apks | Where-Object { $_.Name -match 'arm64' } | Select-Object -First 1
            if (-not $apk) { $apk = $apks | Select-Object -First 1 }
            if (-not $apk) {
                Write-Warning ' 没有找到本次构建的 APK，跳过安装。'
                $installFailed = $true
            } else {
                Write-Output ('    install {0}  (versionCode={1})  -> {2}' -f $apk.Name, $code, $serial)
                if (-not (Install-Apk $adb $serial $apk ([bool]$Replace) 'com.husir.mobile.video')) { $installFailed = $true }
            }
        }
    }
}

Write-Output ''
Write-Output '==== summary ===='
foreach ($r in $results) {
    Write-Output ('{0,-8} exit={1} {2,5}s  code={3}  {4}' -f $r.Mode, $r.Exit, $r.Seconds, $r.Code, $r.Name)
}
if ($installed -gt 0) { Write-Output ('before build, installed on {0}: versionCode={1}' -f $serial, $installed) }
$failed = ($results | Where-Object { $_.Exit -ne 0 }).Count -gt 0
if ($failed) { Write-Output 'BUILD FAILED' } elseif ($installFailed) { Write-Output 'BUILD OK / INSTALL FAILED' } else { Write-Output 'BUILD OK' }
exit ($(if ($failed -or $installFailed) { 1 } else { 0 }))

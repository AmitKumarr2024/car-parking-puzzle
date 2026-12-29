$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\dev-common.ps1"

$stopwatch = [System.Diagnostics.Stopwatch]::StartNew()
$mutex = $null
$locationPushed = $false
$initScriptPath = Join-Path $env:TEMP "traffic-puzzle-build-$PID-$([guid]::NewGuid().ToString('N')).gradle"
$projectRootPath = [System.IO.Path]::GetFullPath($script:ProjectRoot)
$projectRootHashAlgorithm = [System.Security.Cryptography.SHA256]::Create()
try {
    $projectRootHash = [BitConverter]::ToString(
        $projectRootHashAlgorithm.ComputeHash([Text.Encoding]::UTF8.GetBytes($projectRootPath.ToLowerInvariant()))
    ).Replace('-', '').Substring(0, 12).ToLowerInvariant()
} finally {
    $projectRootHashAlgorithm.Dispose()
}
$buildRootName = "traffic-puzzle-gradle-build-$projectRootHash"
$isolatedBuildRoot = Join-Path $env:TEMP $buildRootName
try {
    $mutex = Enter-DevMutex -Name 'TrafficPuzzleGradleBuild' -TimeoutSeconds 900
    Push-Location $script:ProjectRoot
    $locationPushed = $true
    $gradleWrapper = Join-Path $script:ProjectRoot 'gradlew.bat'
    if (-not (Test-Path $gradleWrapper)) {
        throw "Gradle wrapper not found at '$gradleWrapper'."
    }

    $initScript = @'
def isolatedRoot = new File(System.getProperty("java.io.tmpdir"), "traffic-puzzle-gradle-build")
gradle.beforeProject { project ->
    project.buildDir = new File(isolatedRoot, project.path.replace(':', '_'))
}
'@
    $initScript.Replace('traffic-puzzle-gradle-build', $buildRootName) |
        Set-Content -LiteralPath $initScriptPath -Encoding Ascii

    Write-Host "Building the Android debug APK in the isolated incremental directory '$isolatedBuildRoot'..."
    & $gradleWrapper '--init-script' $initScriptPath ':android:assembleDebug' '--console=plain' '--no-parallel'
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle assembleDebug failed with exit code $LASTEXITCODE. No APK will be deployed."
    }

    $builtApkDirectory = Join-Path $isolatedBuildRoot '_android\outputs\apk\debug'
    $builtApk = Get-ChildItem -LiteralPath $builtApkDirectory -Filter '*.apk' -File -ErrorAction SilentlyContinue |
        Sort-Object LastWriteTimeUtc -Descending |
        Select-Object -First 1
    if (-not $builtApk) {
        throw "Gradle reported success, but no debug APK was found in '$builtApkDirectory'."
    }

    $apkDirectory = Join-Path $script:ProjectRoot 'android\build\outputs\apk\debug'
    New-Item -ItemType Directory -Path $apkDirectory -Force | Out-Null
    $apkPath = Join-Path $apkDirectory 'startup-loading-debug.apk'
    Copy-Item -LiteralPath $builtApk.FullName -Destination $apkPath -Force
    $apk = Get-Item -LiteralPath $apkPath
    Write-Host "BUILD SUCCESS: $($apk.FullName)"
}
catch {
    Write-Error $_
    throw
}
finally {
    $stopwatch.Stop()
    Write-Host ("Build duration: {0:mm\:ss\.fff}" -f $stopwatch.Elapsed)
    if ($locationPushed) {
        Pop-Location
    }
    if (Test-Path -LiteralPath $initScriptPath -PathType Leaf) {
        Remove-Item -LiteralPath $initScriptPath -Force -ErrorAction SilentlyContinue
    }
    if ($mutex) {
        Exit-DevMutex -Mutex $mutex
    }
}

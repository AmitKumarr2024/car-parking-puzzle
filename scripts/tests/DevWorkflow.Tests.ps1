. "$PSScriptRoot\..\dev-common.ps1"

function New-TestWorkflowReadinessFixture {
    $readyFile = Join-Path $env:TEMP "traffic-puzzle-test-assets-$([guid]::NewGuid().ToString('N')).ready"
    $stopFile = "$readyFile.stop"
    $process = Get-Process -Id $PID
    $processStartTimeUtcTicks = $process.StartTime.ToUniversalTime().Ticks
    $processPath = [string]$process.Path
    $syncService = [pscustomobject]@{
        Process = $process
        ProcessStartTimeUtcTicks = $processStartTimeUtcTicks
        ProcessPath = $processPath
        StopFile = $stopFile
    }
    $logcatService = [pscustomobject]@{
        Name = 'Logcat'
        Process = $process
        ProcessStartTimeUtcTicks = $processStartTimeUtcTicks
        ProcessPath = $processPath
        OutputQueue = [System.Collections.Concurrent.ConcurrentQueue[string]]::new()
        Ready = $false
        LastOutput = $null
    }
    $metadata = [ordered]@{
        ProcessId = $process.Id
        StartTimeUtcTicks = $processStartTimeUtcTicks
        ExecutablePath = $processPath
        StopFile = $stopFile
    } | ConvertTo-Json -Compress
    Set-Content -LiteralPath $readyFile -Value $metadata -Encoding Ascii

    return [pscustomobject]@{
        ReadyFile = $readyFile
        LogcatService = $logcatService
        SyncService = $syncService
    }
}

Describe 'Development workflow startup readiness' {
    It 'keeps verified Logcat readiness across adb process restarts' {
        $fixture = New-TestWorkflowReadinessFixture
        try {
            $fixture.LogcatService.OutputQueue.Enqueue(
                'Logcat: LOGCAT_READY: live log stream verified for the selected device.'
            )
            Receive-WorkflowServiceOutput -Service $fixture.LogcatService

            if (-not (Test-WorkflowStartupServicesReady `
                        -LogcatService $fixture.LogcatService `
                        -AssetSyncService $fixture.SyncService `
                        -AssetSyncReadyFile $fixture.ReadyFile)) {
                throw 'Startup readiness was lost after the verified ADB Logcat process marker disappeared.'
            }
        } finally {
            Remove-Item -LiteralPath $fixture.ReadyFile -Force -ErrorAction SilentlyContinue
        }
    }

    It 'does not report ready until Logcat verifies its stream and current asset metadata exists' {
        $fixture = New-TestWorkflowReadinessFixture
        try {
            if (Test-WorkflowStartupServicesReady `
                    -LogcatService $fixture.LogcatService `
                    -AssetSyncService $fixture.SyncService `
                    -AssetSyncReadyFile $fixture.ReadyFile) {
                throw 'Startup was reported ready before Logcat verified its live stream.'
            }

            $fixture.LogcatService.Ready = $true
            Remove-Item -LiteralPath $fixture.ReadyFile -Force
            if (Test-WorkflowStartupServicesReady `
                    -LogcatService $fixture.LogcatService `
                    -AssetSyncService $fixture.SyncService `
                    -AssetSyncReadyFile $fixture.ReadyFile) {
                throw 'Startup was reported ready before asset-sync metadata was published.'
            }
        } finally {
            Remove-Item -LiteralPath $fixture.ReadyFile -Force -ErrorAction SilentlyContinue
        }
    }

    It 'accepts readiness published on the final timeout poll after queued service output is drained' {
        $fixture = New-TestWorkflowReadinessFixture
        try {
            $fixture.LogcatService.OutputQueue.Enqueue(
                'Logcat: LOGCAT_READY: live log stream verified for the selected device.'
            )
            $beforeDrain = Get-WorkflowStartupReadinessDecision `
                -LogcatService $fixture.LogcatService `
                -AssetSyncService $fixture.SyncService `
                -AssetSyncReadyFile $fixture.ReadyFile `
                -ElapsedSeconds 30
            if ($beforeDrain -ne 'TimedOut') {
                throw "Expected pending Logcat output to remain unready before draining; got '$beforeDrain'."
            }

            Receive-WorkflowServiceOutput -Service $fixture.LogcatService
            $afterDrain = Get-WorkflowStartupReadinessDecision `
                -LogcatService $fixture.LogcatService `
                -AssetSyncService $fixture.SyncService `
                -AssetSyncReadyFile $fixture.ReadyFile `
                -ElapsedSeconds 30
            if ($afterDrain -ne 'Ready') {
                throw "The timeout poll rejected services that became ready while output was drained; got '$afterDrain'."
            }
        } finally {
            Remove-Item -LiteralPath $fixture.ReadyFile -Force -ErrorAction SilentlyContinue
        }
    }

    It 'rejects asset readiness metadata belonging to another workflow stop signal' {
        $fixture = New-TestWorkflowReadinessFixture
        try {
            $metadata = Get-Content -LiteralPath $fixture.ReadyFile -Raw | ConvertFrom-Json
            $metadata.StopFile = "$($fixture.ReadyFile).stale"
            $metadata | ConvertTo-Json -Compress |
                Set-Content -LiteralPath $fixture.ReadyFile -Encoding Ascii

            $rejected = $false
            try {
                Test-AssetSyncMetadataReady -ReadyFile $fixture.ReadyFile -SyncService $fixture.SyncService
            } catch {
                $rejected = $_.Exception.Message -match 'does not match the started service'
            }
            if (-not $rejected) {
                throw 'Asset-sync metadata from another workflow session was not rejected.'
            }
        } finally {
            Remove-Item -LiteralPath $fixture.ReadyFile -Force -ErrorAction SilentlyContinue
        }
    }
}

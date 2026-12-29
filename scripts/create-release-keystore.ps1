param(
    [switch]$ConfigureExisting
)

$ErrorActionPreference = 'Stop'

$repoRoot = Split-Path -Parent $PSScriptRoot
$androidDirectory = Join-Path $repoRoot 'android'
$keystoreDirectory = Join-Path $env:USERPROFILE '.android\keystores'
$keystorePath = Join-Path $keystoreDirectory 'car-parking-puzzle-release.jks'
$propertiesPath = Join-Path $androidDirectory 'keystore.properties'
$propertiesRelativePath = 'android/keystore.properties'
$keyAlias = 'dailyseeto-car-parking-puzzle-release'
$temporaryCsrPath = Join-Path $env:TEMP "car-parking-puzzle-$([guid]::NewGuid().ToString('N')).csr"
$signingPropertyNames = @(
    'ANDROID_RELEASE_STORE_FILE',
    'ANDROID_RELEASE_STORE_PASSWORD',
    'ANDROID_RELEASE_KEY_ALIAS',
    'ANDROID_RELEASE_KEY_PASSWORD'
)
$oldSigningEnvironment = @{}
foreach ($name in $signingPropertyNames) {
    $oldSigningEnvironment[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
}
$storePassword = $null
$keyPassword = $null

function ConvertFrom-SecurePromptValue {
    param([System.Security.SecureString]$Value)

    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($Value)
    try {
        return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
    }
}

function Read-ConfirmedSigningPassword {
    param([string]$Name)

    $secret = $null
    $confirmation = $null
    try {
        $secret = Read-Host -Prompt "Enter a 24+ character $Name (input is hidden)" -AsSecureString
        $confirmation = Read-Host -Prompt "Confirm the $Name (input is hidden)" -AsSecureString
        if ($secret.Length -lt 24) {
            throw "$Name must contain at least 24 characters."
        }

        $plainSecret = ConvertFrom-SecurePromptValue -Value $secret
        $plainConfirmation = ConvertFrom-SecurePromptValue -Value $confirmation
        if (-not [string]::Equals(
                $plainSecret,
                $plainConfirmation,
                [StringComparison]::Ordinal
            )) {
            throw "$Name confirmation did not match."
        }
        if ($plainSecret -notmatch '^[\x21-\x7E]+$') {
            throw "$Name must use printable non-space ASCII characters."
        }
        return $plainSecret
    } finally {
        if ($secret) {
            $secret.Dispose()
        }
        if ($confirmation) {
            $confirmation.Dispose()
        }
        $plainSecret = $null
        $plainConfirmation = $null
    }
}

function Set-RestrictedFileSystemAcl {
    param(
        [string]$Path,
        [bool]$IsDirectory
    )

    $icacls = Get-Command icacls.exe -ErrorAction Stop
    $currentUserSid = [System.Security.Principal.WindowsIdentity]::GetCurrent().User.Value
    $systemSid = 'S-1-5-18'
    $allowedSids = @($currentUserSid, $systemSid)

    $inheritanceResult = Invoke-NativeCommand `
        -FilePath $icacls.Source `
        -Arguments @($Path, '/inheritance:r')
    if ($inheritanceResult.ExitCode -ne 0 -or
        @($inheritanceResult.Output | Where-Object { $_.IsError }).Count -gt 0) {
        throw "icacls failed to remove inherited permissions (exit code $($inheritanceResult.ExitCode))."
    }

    $acl = Get-Acl -LiteralPath $Path
    $existingRules = $acl.GetAccessRules(
        $true,
        $false,
        [System.Security.Principal.SecurityIdentifier]
    )
    $unexpectedSids = @(
        $existingRules |
            ForEach-Object { $_.IdentityReference.Value } |
            Where-Object { $_ -notin $allowedSids } |
            Select-Object -Unique
    )
    if ($unexpectedSids.Count -gt 0) {
        $grantRemoval = Invoke-NativeCommand `
            -FilePath $icacls.Source `
            -Arguments (@($Path, '/remove:g') + @($unexpectedSids | ForEach-Object { "*$_" }))
        if ($grantRemoval.ExitCode -ne 0 -or
            @($grantRemoval.Output | Where-Object { $_.IsError }).Count -gt 0) {
            throw "icacls failed to remove other explicit grants (exit code $($grantRemoval.ExitCode))."
        }
        $denyRemoval = Invoke-NativeCommand `
            -FilePath $icacls.Source `
            -Arguments (@($Path, '/remove:d') + @($unexpectedSids | ForEach-Object { "*$_" }))
        if ($denyRemoval.ExitCode -ne 0 -or
            @($denyRemoval.Output | Where-Object { $_.IsError }).Count -gt 0) {
            throw "icacls failed to remove other explicit deny entries (exit code $($denyRemoval.ExitCode))."
        }
    }

    $allowedSidArgs = @($allowedSids | ForEach-Object { "*$_" })
    $denyRemoval = Invoke-NativeCommand `
        -FilePath $icacls.Source `
        -Arguments (@($Path, '/remove:d') + $allowedSidArgs)
    if ($denyRemoval.ExitCode -ne 0 -or
        @($denyRemoval.Output | Where-Object { $_.IsError }).Count -gt 0) {
        throw "icacls failed to remove deny entries for the owner or SYSTEM (exit code $($denyRemoval.ExitCode))."
    }

    $permissions = if ($IsDirectory) { '(OI)(CI)F' } else { 'F' }
    $grantResult = Invoke-NativeCommand `
        -FilePath $icacls.Source `
        -Arguments @(
            $Path,
            '/grant:r',
            "*$currentUserSid`:$permissions",
            "*$systemSid`:$permissions"
        )
    if ($grantResult.ExitCode -ne 0 -or
        @($grantResult.Output | Where-Object { $_.IsError }).Count -gt 0) {
        throw "icacls failed to grant restricted permissions (exit code $($grantResult.ExitCode))."
    }

    $verifiedAcl = Get-Acl -LiteralPath $Path
    if (-not $verifiedAcl.AreAccessRulesProtected) {
        throw 'ACL verification failed: inherited permissions remain enabled.'
    }
    $verifiedRules = $verifiedAcl.GetAccessRules(
        $true,
        $true,
        [System.Security.Principal.SecurityIdentifier]
    )
    if ($verifiedRules.Count -ne 2) {
        throw 'ACL verification failed: the object does not have exactly two access rules.'
    }
    foreach ($rule in $verifiedRules) {
        $sid = $rule.IdentityReference.Value
        if ($sid -notin $allowedSids -or
            $rule.AccessControlType -ne [System.Security.AccessControl.AccessControlType]::Allow -or
            $rule.FileSystemRights -ne [System.Security.AccessControl.FileSystemRights]::FullControl -or
            $rule.IsInherited) {
            throw 'ACL verification failed: permissions are not limited to the current user and SYSTEM.'
        }
        if ($IsDirectory) {
            $expectedInheritance = [System.Security.AccessControl.InheritanceFlags]::ContainerInherit `
                -bor [System.Security.AccessControl.InheritanceFlags]::ObjectInherit
            if ($rule.InheritanceFlags -ne $expectedInheritance) {
                throw 'ACL verification failed: directory permissions do not safely inherit to children.'
            }
        } elseif ($rule.InheritanceFlags -ne [System.Security.AccessControl.InheritanceFlags]::None) {
            throw 'ACL verification failed: file permissions unexpectedly inherit.'
        }
    }
}

function ConvertTo-JavaPropertyValue {
    param([string]$Value)

    $escaped = $Value.Replace('\', '\\')
    $escaped = $escaped.Replace(':', '\:')
    $escaped = $escaped.Replace('=', '\=')
    $escaped = $escaped.Replace('#', '\#')
    $escaped = $escaped.Replace('!', '\!')
    return $escaped
}

function Invoke-NativeCommand {
    param(
        [string]$FilePath,
        [string[]]$Arguments
    )

    $previousErrorActionPreference = $ErrorActionPreference
    $nativePreference = Get-Variable `
        -Name 'PSNativeCommandUseErrorActionPreference' `
        -ErrorAction SilentlyContinue
    if ($nativePreference) {
        $previousNativePreference = $PSNativeCommandUseErrorActionPreference
    }

    try {
        $ErrorActionPreference = 'Continue'
        if ($nativePreference) {
            $PSNativeCommandUseErrorActionPreference = $false
        }
        $output = @(& $FilePath @Arguments 2>&1)
        $exitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousErrorActionPreference
        if ($nativePreference) {
            $PSNativeCommandUseErrorActionPreference = $previousNativePreference
        }
    }

    $lines = @(
        foreach ($entry in $output) {
            [pscustomobject]@{
                Text = [string]$entry
                IsError = $entry -is [System.Management.Automation.ErrorRecord]
            }
        }
    )
    return [pscustomobject]@{
        ExitCode = $exitCode
        Output = $lines
    }
}

function Get-KeytoolDiagnostics {
    param(
        [object[]]$Output,
        [string]$KeytoolPath
    )

    $messages = @($Output | ForEach-Object { $_.Text })
    $warnings = @(
        foreach ($isErrorStream in @($true, $false)) {
            $streamMessages = @(
                $Output |
                    Where-Object { $_.IsError -eq $isErrorStream } |
                    ForEach-Object { $_.Text }
            )
            if ($streamMessages.Count -eq 0) {
                continue
            }

            $combinedOutput = (($streamMessages -join ' ') -replace '\s+', ' ').Trim()
            $keytoolPrefix = [regex]::Escape([IO.Path]::GetFileName($KeytoolPath)) + '\s*:\s*'
            $combinedOutput = [regex]::Replace(
                $combinedOutput,
                $keytoolPrefix,
                '',
                [Text.RegularExpressions.RegexOptions]::IgnoreCase
            )
            $warningMatches = [regex]::Matches(
                $combinedOutput,
                '(?i)\bWarning\s*:\s*(.*?)(?=\s+\bWarning\s*:|\s+\b(?:keytool\s+)?(?:error|fatal)\s*:|$)'
            )
            foreach ($warningMatch in $warningMatches) {
                $warningMatch.Groups[1].Value.Trim()
            }
        }
    )
    $ignoredKeyPasswordWarnings = @(
        $warnings | Where-Object {
            $_ -match '(?i)Different store and key passwords not supported|Ignoring user-specified -keypass'
        }
    )
    $knownJksWarningPattern =
        '(?i)^The JKS keystore uses a proprietary format\.\s*It is recommended to migrate to PKCS12(?:\.|\s+which is an industry standard format using\s+"keytool\s+-importkeystore\s+-srckeystore\s+.+?\s+-destkeystore\s+.+?\s+-deststoretype\s+pkcs12"\.?)?$'
    $unexpectedWarnings = @(
        $warnings | Where-Object {
            $_ -notmatch $knownJksWarningPattern -and
                $_ -notmatch '(?i)Different store and key passwords not supported|Ignoring user-specified -keypass'
        }
    )
    $explicitErrors = @(
        $messages | Where-Object { $_ -match '(?i)\b(?:keytool\s+)?(?:error|fatal)\s*:' }
    )

    return [pscustomobject]@{
        Messages = $messages
        Warnings = $warnings
        IgnoredKeyPasswordWarnings = $ignoredKeyPasswordWarnings
        UnexpectedWarnings = $unexpectedWarnings
        ExplicitErrors = $explicitErrors
    }
}

function Invoke-Keytool {
    param([string[]]$Arguments)

    $result = Invoke-NativeCommand -FilePath $keytool.Source -Arguments $Arguments
    $classification = Get-KeytoolDiagnostics -Output $result.Output -KeytoolPath $keytool.Source
    $messages = $classification.Messages
    $warnings = $classification.Warnings
    $ignoredKeyPasswordWarnings = $classification.IgnoredKeyPasswordWarnings
    $unexpectedWarnings = $classification.UnexpectedWarnings
    $explicitErrors = $classification.ExplicitErrors

    if ($ignoredKeyPasswordWarnings.Count -gt 0) {
        $diagnostic = Protect-KeytoolDiagnostic -Messages $ignoredKeyPasswordWarnings
        throw "keytool reported that it ignored the private-key password (exit code $($result.ExitCode)): $diagnostic"
    }
    if ($unexpectedWarnings.Count -gt 0) {
        $diagnostic = Protect-KeytoolDiagnostic -Messages $unexpectedWarnings
        throw "keytool emitted an unexpected warning (exit code $($result.ExitCode)): $diagnostic"
    }
    if ($explicitErrors.Count -gt 0 -or $result.ExitCode -ne 0) {
        $diagnosticMessages = @($explicitErrors)
        if ($diagnosticMessages.Count -eq 0) {
            $diagnosticMessages = @(
                $result.Output |
                    Where-Object { $_.IsError } |
                    ForEach-Object { $_.Text } |
                    Select-Object -First 3
            )
        }
        if ($diagnosticMessages.Count -eq 0) {
            $diagnosticMessages = @($messages | Select-Object -First 3)
        }
        $diagnostic = Protect-KeytoolDiagnostic -Messages $diagnosticMessages
        throw "keytool failed with exit code $($result.ExitCode): $diagnostic"
    }
    if ($warnings.Count -gt 0) {
        Write-Warning 'keytool emitted the standard JKS format advisory; continuing only after integrity checks.'
    }

    return [pscustomobject]@{
        ExitCode = $result.ExitCode
        Output = $messages
    }
}

function Protect-KeytoolDiagnostic {
    param([string[]]$Messages)

    $secrets = @($storePassword, $keyPassword) |
        Where-Object { -not [string]::IsNullOrEmpty($_) }
    $safeMessages = foreach ($message in $Messages) {
        $safeMessage = $message
        foreach ($secret in $secrets) {
            $safeMessage = $safeMessage.Replace($secret, '[redacted]')
        }
        $safeMessage
    }
    return ($safeMessages -join ' | ')
}

try {
    $keystoreExists = Test-Path -LiteralPath $keystorePath
    if ($ConfigureExisting -and -not $keystoreExists) {
        throw "The existing release keystore was not found at '$keystorePath'."
    }
    if (-not $ConfigureExisting -and $keystoreExists) {
        throw "Refusing to overwrite existing keystore '$keystorePath'."
    }
    if (Test-Path -LiteralPath $propertiesPath) {
        throw "Refusing to overwrite existing signing configuration '$propertiesPath'."
    }

    $git = Get-Command git -ErrorAction Stop
    & $git.Source -C $repoRoot check-ignore -q -- $propertiesRelativePath
    if ($LASTEXITCODE -ne 0) {
        throw "$propertiesRelativePath is not Git-ignored; refusing to save credentials."
    }

    $driveRoot = [IO.Path]::GetPathRoot($keystoreDirectory)
    $driveName = $driveRoot.Substring(0, 1)
    $drive = Get-PSDrive -Name $driveName -ErrorAction Stop
    if ($drive.Free -lt 100MB) {
        throw "The signing volume has less than 100 MB free; keystore generation stopped."
    }

    $keytool = Get-Command keytool.exe -ErrorAction SilentlyContinue
    if (-not $keytool) {
        $keytool = Get-Command keytool -ErrorAction Stop
    }

    if (-not (Test-Path -LiteralPath $keystoreDirectory)) {
        New-Item -ItemType Directory -Path $keystoreDirectory | Out-Null
    } else {
        $directoryEntries = @(Get-ChildItem -LiteralPath $keystoreDirectory -Force)
        $unexpectedEntries = if ($ConfigureExisting) {
            @($directoryEntries | Where-Object { $_.FullName -ne [IO.Path]::GetFullPath($keystorePath) })
        } else {
            $directoryEntries
        }
        if ($unexpectedEntries.Count -gt 0) {
            throw "The dedicated signing directory contains unexpected entries; inspect it before continuing."
        }
    }
    Set-RestrictedFileSystemAcl -Path $keystoreDirectory -IsDirectory $true

    $storePassword = Read-ConfirmedSigningPassword -Name 'keystore password'
    $keyPassword = Read-ConfirmedSigningPassword -Name 'private-key password'

    $env:ANDROID_RELEASE_STORE_PASSWORD = $storePassword
    $env:ANDROID_RELEASE_KEY_PASSWORD = $keyPassword

    if (-not $ConfigureExisting) {
        $keytoolArguments = @(
            '-genkeypair',
            '-alias', $keyAlias,
            '-keyalg', 'RSA',
            '-keysize', '4096',
            '-validity', '10000',
            '-keystore', $keystorePath,
            '-storetype', 'JKS',
            '-dname', 'CN=Amit Kumar, O=Dailyseeto, L=Gurugram, ST=Haryana, C=IN',
            '-storepass:env', 'ANDROID_RELEASE_STORE_PASSWORD',
            '-keypass:env', 'ANDROID_RELEASE_KEY_PASSWORD',
            '-noprompt'
        )
        $null = Invoke-Keytool -Arguments $keytoolArguments
        if (-not (Test-Path -LiteralPath $keystorePath)) {
            throw 'keytool reported success but did not create the expected keystore.'
        }
    }

    $listingResult = Invoke-Keytool -Arguments @(
        '-list', '-v',
        '-keystore', $keystorePath,
        '-storetype', 'JKS',
        '-storepass:env', 'ANDROID_RELEASE_STORE_PASSWORD'
    )
    $listingText = $listingResult.Output -join "`n"
    if ($listingText -notmatch "(?m)^Alias name: $([regex]::Escape($keyAlias))$" -or
        $listingText -notmatch 'CN=Amit Kumar' -or
        $listingText -notmatch 'O=Dailyseeto' -or
        $listingText -notmatch 'L=Gurugram' -or
        $listingText -notmatch 'ST=Haryana' -or
        $listingText -notmatch 'C=IN') {
        throw 'The generated keystore alias or certificate identity did not match the requested details.'
    }

    if ($listingText -notmatch '(?m)^Entry type: PrivateKeyEntry$') {
        throw 'The generated alias is not a private-key entry.'
    }

    $requestResult = Invoke-Keytool -Arguments @(
        '-certreq',
        '-alias', $keyAlias,
        '-keystore', $keystorePath,
        '-storetype', 'JKS',
        '-file', $temporaryCsrPath,
        '-storepass:env', 'ANDROID_RELEASE_STORE_PASSWORD',
        '-keypass:env', 'ANDROID_RELEASE_KEY_PASSWORD'
    )
    if (-not (Test-Path -LiteralPath $temporaryCsrPath) -or
        (Get-Item -LiteralPath $temporaryCsrPath).Length -eq 0) {
        throw 'keytool did not produce a certificate request; private-key verification failed.'
    }

    Set-RestrictedFileSystemAcl -Path $keystorePath -IsDirectory $false

    New-Item -ItemType File -Path $propertiesPath | Out-Null
    Set-RestrictedFileSystemAcl -Path $propertiesPath -IsDirectory $false
    $propertiesText = @(
        "ANDROID_RELEASE_STORE_FILE=$(ConvertTo-JavaPropertyValue -Value $keystorePath)"
        "ANDROID_RELEASE_STORE_PASSWORD=$(ConvertTo-JavaPropertyValue -Value $storePassword)"
        "ANDROID_RELEASE_KEY_ALIAS=$keyAlias"
        "ANDROID_RELEASE_KEY_PASSWORD=$(ConvertTo-JavaPropertyValue -Value $keyPassword)"
    ) -join "`r`n"
    [IO.File]::WriteAllText(
        $propertiesPath,
        $propertiesText + "`r`n",
        [Text.Encoding]::ASCII
    )
    Set-RestrictedFileSystemAcl -Path $propertiesPath -IsDirectory $false

    foreach ($name in $signingPropertyNames) {
        Remove-Item -LiteralPath "Env:\$name" -ErrorAction SilentlyContinue
    }

    Push-Location $repoRoot
    try {
        $gradleResult = Invoke-NativeCommand `
            -FilePath (Join-Path $repoRoot 'gradlew.bat') `
            -Arguments @(':android:validateReleaseSigning', '--console=plain')
        foreach ($line in $gradleResult.Output) {
            Write-Host $line.Text
        }
    } finally {
        Pop-Location
    }
    if ($gradleResult.ExitCode -ne 0) {
        throw "Gradle release signing validation failed with exit code $($gradleResult.ExitCode)."
    }

    if ($ConfigureExisting) {
        Write-Host 'Existing release keystore verified and signing configured.'
    } else {
        Write-Host 'Release keystore generated and verified.'
    }
    Write-Host "Keystore: $keystorePath"
    Write-Host "Alias: $keyAlias"
    Write-Host "Ignored signing properties: $propertiesPath"
    Write-Host 'Gradle :android:validateReleaseSigning: PASS'
} catch {
    throw
} finally {
    if (Test-Path -LiteralPath $temporaryCsrPath) {
        Remove-Item -LiteralPath $temporaryCsrPath -Force
    }
    foreach ($name in $signingPropertyNames) {
        $oldValue = $oldSigningEnvironment[$name]
        if ($null -eq $oldValue) {
            Remove-Item -LiteralPath "Env:\$name" -ErrorAction SilentlyContinue
        } else {
            [Environment]::SetEnvironmentVariable($name, $oldValue, 'Process')
        }
    }
    $storePassword = $null
    $keyPassword = $null
}

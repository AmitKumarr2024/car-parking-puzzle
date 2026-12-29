$scriptPath = Join-Path $PSScriptRoot '..\create-release-keystore.ps1'
$tokens = $null
$parseErrors = $null
$scriptAst = [System.Management.Automation.Language.Parser]::ParseFile(
    (Resolve-Path -LiteralPath $scriptPath).Path,
    [ref]$tokens,
    [ref]$parseErrors
)
if ($parseErrors.Count -gt 0) {
    throw 'The release keystore script could not be parsed for tests.'
}

$diagnosticsFunction = $scriptAst.Find(
    {
        param($node)
        $node -is [System.Management.Automation.Language.FunctionDefinitionAst] -and
            $node.Name -eq 'Get-KeytoolDiagnostics'
    },
    $true
)
if (-not $diagnosticsFunction) {
    throw 'Get-KeytoolDiagnostics was not found in the release keystore script.'
}
. ([scriptblock]::Create($diagnosticsFunction.Extent.Text))

function Get-TestKeytoolDiagnostics {
    param([string[]]$Lines)

    $output = @(
        foreach ($line in $Lines) {
            [pscustomobject]@{
                Text = $line
                IsError = $true
            }
        }
    )
    Get-KeytoolDiagnostics -Output $output -KeytoolPath 'C:\Java\bin\keytool.exe'
}

Describe 'Release keystore keytool warning classification' {
    It 'accepts the short JKS migration advisory split across output records' {
        $result = Get-TestKeytoolDiagnostics -Lines @(
            'keytool.exe : Warning:',
            'keytool.exe : The JKS keystore uses a proprietary format.',
            'It is recommended to migrate to PKCS12'
        )

        $result.Warnings.Count | Should Be 1
        $result.UnexpectedWarnings.Count | Should Be 0
    }

    It 'accepts the standard extended JKS advisory and migration command' {
        $result = Get-TestKeytoolDiagnostics -Lines @(
            'Warning:',
            'The JKS keystore uses a proprietary format. It is recommended to migrate to PKCS12 which is an industry standard format using "keytool -importkeystore -srckeystore C:\Users\user\.android\keystores\release.jks -destkeystore C:\Users\user\.android\keystores\release.jks -deststoretype pkcs12".'
        )

        $result.Warnings.Count | Should Be 1
        $result.UnexpectedWarnings.Count | Should Be 0
    }

    It 'rejects an unrelated warning' {
        $result = Get-TestKeytoolDiagnostics -Lines @('Warning: unexpected keytool warning')

        $result.UnexpectedWarnings.Count | Should Be 1
    }

    It 'classifies an ignored private-key password warning as fatal' {
        $result = Get-TestKeytoolDiagnostics -Lines @(
            'Warning:',
            'Different store and key passwords not supported for PKCS12 KeyStores. Ignoring user-specified -keypass value.'
        )

        $result.IgnoredKeyPasswordWarnings.Count | Should Be 1
    }

    It 'identifies a genuine keytool error' {
        $result = Get-TestKeytoolDiagnostics -Lines @(
            'keytool error: java.io.IOException: Keystore was tampered with, or password was incorrect'
        )

        $result.ExplicitErrors.Count | Should Be 1
    }
}

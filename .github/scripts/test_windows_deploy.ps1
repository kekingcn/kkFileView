$ErrorActionPreference = 'Stop'
$Tokens = $null
$ParseErrors = $null
$ScriptPath = Join-Path $PSScriptRoot 'remote_windows_deploy.ps1'
$Ast = [System.Management.Automation.Language.Parser]::ParseFile($ScriptPath, [ref]$Tokens, [ref]$ParseErrors)
if ($ParseErrors.Count -gt 0) { throw ($ParseErrors | Out-String) }
foreach ($Name in @('Resolve-ActiveConfigPath', 'Set-SecureActuatorDefaults')) {
    $FunctionAst = $Ast.Find({ param($Node) $Node -is [System.Management.Automation.Language.FunctionDefinitionAst] -and $Node.Name -eq $Name }, $true)
    if (-not $FunctionAst) { throw "Missing function: $Name" }
    . ([scriptblock]::Create($FunctionAst.Extent.Text))
}

$TempRoot = Join-Path ([System.IO.Path]::GetTempPath()) ('kkfileview-deploy-test-' + [guid]::NewGuid().ToString('N'))
try {
    $Bin = New-Item -ItemType Directory -Path (Join-Path $TempRoot 'bin')
    $Config = New-Item -ItemType Directory -Path (Join-Path $TempRoot 'config')
    $ActiveFile = Join-Path $Config.FullName 'test.properties'
    $Utf8 = New-Object System.Text.UTF8Encoding($false)
    $Original = "# Preserve Unicode: 中文`r`ncustom.value = unchanged`r`nmanagement.endpoints.web.exposure.include = health,info,metrics`r`nmanagement.endpoint.health.show-details = always`r`n"
    [System.IO.File]::WriteAllText($ActiveFile, $Original, $Utf8)
    $Resolved = Resolve-ActiveConfigPath -CommandLines @('java -Dspring.config.location=..\config\test.properties -jar kkFileView-5.0.jar') -WorkingDirectory $Bin.FullName
    if ($Resolved -ne $ActiveFile) { throw 'Did not resolve the runtime configuration override' }
    Set-SecureActuatorDefaults -ConfigPath $Resolved
    $Expected = $Original.Replace('health,info,metrics', 'health').Replace('show-details = always', 'show-details = never')
    $Actual = [System.IO.File]::ReadAllText($Resolved, $Utf8)
    if ($Actual -cne $Expected) { throw 'Migration altered unrelated configuration or missed a security default' }
    Set-SecureActuatorDefaults -ConfigPath $Resolved
    if ([System.IO.File]::ReadAllText($Resolved, $Utf8) -cne $Expected) { throw 'Migration is not idempotent' }

    [System.IO.File]::WriteAllText($ActiveFile, 'custom.value = unchanged', $Utf8)
    Set-SecureActuatorDefaults -ConfigPath $ActiveFile
    $Actual = [System.IO.File]::ReadAllText($ActiveFile, $Utf8)
    if ($Actual -notmatch 'management.endpoints.web.exposure.include = health' -or $Actual -notmatch 'management.endpoint.health.show-details = never') {
        throw 'Missing properties were not added'
    }
    $Rejected = $false
    try { Resolve-ActiveConfigPath -CommandLines @('java -jar app.jar') -WorkingDirectory $Bin.FullName } catch { $Rejected = $true }
    if (-not $Rejected) { throw 'Unknown active configuration must fail closed' }
    # Run the distributed script from outside bin, as with a shortcut or a scheduled task.
    $App = Join-Path $TempRoot 'preview app'
    $AppBin = New-Item -ItemType Directory -Path (Join-Path $App 'bin') -Force
    $Log = New-Item -ItemType Directory -Path (Join-Path $App 'log')
    $Startup = Join-Path $AppBin.FullName 'startup.bat'
    Copy-Item (Join-Path $PSScriptRoot '..\..\server\src\main\bin\startup.bat') $Startup
    # Run a tiny real jar so control returns to startup.bat after java.exe exits.
    $Source = Join-Path $TempRoot 'StartupProbe.java'
    $Jar = Join-Path $AppBin.FullName 'kkFileView-test.jar'
    Set-Content -LiteralPath $Source -Encoding Ascii -Value @'
public class StartupProbe {
    public static void main(String[] args) {
        System.out.println(System.getProperty("user.dir"));
        System.out.println(System.getProperty("spring.config.location"));
        System.exit(17);
    }
}
'@
    & javac -d $TempRoot $Source
    if ($LASTEXITCODE -ne 0) { throw 'Could not compile startup probe' }
    & jar --create --file $Jar --main-class StartupProbe -C $TempRoot StartupProbe.class
    if ($LASTEXITCODE -ne 0) { throw 'Could not package startup probe' }

    # Observe the return code and directory in the same cmd.exe as the batch file.
    $Caller = Join-Path $TempRoot 'caller.bat'
    Set-Content -LiteralPath $Caller -Encoding Ascii -Value @(
        '@echo off',
        'call "%~dp0preview app\bin\startup.bat"',
        'if not "%errorlevel%"=="17" exit /b 1',
        'cd > "%~dp0after.txt"',
        'exit /b 0'
    )
    Push-Location $TempRoot
    try {
        & $Caller
        if ($LASTEXITCODE -ne 0) { throw 'Startup did not propagate the Java exit code' }
    } finally {
        Pop-Location
    }
    if ((Get-Content -LiteralPath (Join-Path $TempRoot 'after.txt')) -ne $TempRoot) {
        throw 'Startup did not restore the caller directory'
    }
    $Trace = Get-Content -LiteralPath (Join-Path $Log.FullName 'kkFileView.log')
    if ($Trace[0] -ne $AppBin.FullName -or $Trace[1] -ne '..\config\application.properties') {
        throw 'Startup used an unexpected working directory or config path'
    }

    Write-Host 'Windows deployment syntax and configuration migration tests passed'
} finally {
    if (Test-Path $TempRoot) { Remove-Item -LiteralPath $TempRoot -Recurse -Force }
}

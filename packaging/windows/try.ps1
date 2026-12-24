# Installs Flashdance's installer, tries what it installed, removes it, and tries the zip: packaging/check.py.
param([Parameter(Mandatory)][string]$Folder)
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$env:PYTHONUTF8 = '1'
$packaging = Split-Path $PSScriptRoot
$version = [regex]::Match((Get-Content "$packaging/../gradle/libs.versions.toml" -Raw), '(?m)^flashdance = "(.*?)"').Groups[1].Value
$work = Join-Path ([IO.Path]::GetTempPath()) "flashdance-try-$PID"
New-Item -ItemType Directory $work | Out-Null

function Invoke-Installer([string]$What, [string]$Package) {
    $log = Join-Path $work "msi$What.log"
    $done = Start-Process msiexec.exe -ArgumentList "/$What", "`"$Package`"", '/qn', '/norestart', '/l*v', "`"$log`"" -Wait -PassThru
    if ($done.ExitCode -ne 0) {
        Get-Content $log -Tail 60
        throw "msiexec /$What ended with $($done.ExitCode)"
    }
}
function Find-Entry {
    Get-ItemProperty 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*', 'HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*' -ErrorAction SilentlyContinue |
        Where-Object { $_.PSObject.Properties['DisplayName'] -and $_.DisplayName -eq 'Flashdance' }
}

$msi = (Get-Item "$Folder/flashdance-$version-windows-x64.msi").FullName
Invoke-Installer i $msi
$entry = @(Find-Entry)
if ($entry.Count -ne 1 -or $entry[0].DisplayVersion -ne $version) { throw "Windows lists: $($entry | Out-String)" }
$program = Get-ChildItem "$env:LOCALAPPDATA", "$env:ProgramFiles" -Filter Flashdance.exe -Recurse -Depth 3 -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $program) { throw 'The installer has put Flashdance.exe nowhere' }
Write-Output "Installed as $($program.FullName)"
$menu = Get-ChildItem "$env:APPDATA/Microsoft/Windows/Start Menu", "$env:ProgramData/Microsoft/Windows/Start Menu" -Filter Flashdance.lnk -Recurse
if (-not $menu) { throw 'It is not in the Start menu' }
python "$packaging/check.py" --program $program.FullName --app $program.DirectoryName --version $version
Invoke-Installer x $msi
if ((Test-Path $program.FullName) -or (Find-Entry)) { throw 'Removing it leaves it there' }

Expand-Archive "$Folder/flashdance-$version-windows-x64.zip" "$work/zip"
python "$packaging/check.py" --program "$work/zip/Flashdance/Flashdance.exe" --app "$work/zip/Flashdance" --version $version
Remove-Item -Recurse -Force $work
Write-Output 'Both are good.'

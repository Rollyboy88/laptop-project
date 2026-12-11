<#
.SYNOPSIS
    Unregisters and removes LaptopKeyCredProvider.dll from Windows.
    Run in PowerShell as Administrator.
#>

$identity = [Security.Principal.WindowsIdentity]::GetCurrent()
$principal = New-Object Security.Principal.WindowsPrincipal($identity)
if (-not $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    Write-Host "[!] Run PowerShell as Administrator." -ForegroundColor Yellow
    exit 1
}

$clsid = "{7E4B2A91-3C8F-4A1D-9B2E-5F8A1C4D7E20}"
Remove-Item -Path "HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Authentication\Credential Providers\$clsid" -Recurse -Force -ErrorAction SilentlyContinue
Remove-Item -Path "HKLM:\SOFTWARE\Classes\CLSID\$clsid" -Recurse -Force -ErrorAction SilentlyContinue
Remove-Item -Path "$env:SystemRoot\System32\LaptopKeyCredProvider.dll" -Force -ErrorAction SilentlyContinue
Write-Host "[+] LaptopKeyCredProvider removed cleanly." -ForegroundColor Green

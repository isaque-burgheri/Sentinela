$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Adb.Common.ps1')
$sample = @'
  requested permissions:
    android.permission.SEND_SMS
  runtime permissions:
    android.permission.SEND_SMS: granted=true, flags=[ USER_SET ]
    android.permission.RECEIVE_SMS: granted=false, flags=[]
'@
if (-not (Get-SentinelaPermissionState $sample 'android.permission.SEND_SMS')) { throw 'Falhou: permissão concedida.' }
if (Get-SentinelaPermissionState $sample 'android.permission.RECEIVE_SMS') { throw 'Falhou: permissão negada.' }
if (Get-SentinelaPermissionState $sample 'android.permission.CAMERA') { throw 'Falhou: permissão ausente.' }
Test-SentinelaPackage 'br.com.sentinela'
$rejected = $false
try { Test-SentinelaPackage 'br.com.sentinela;reboot' } catch { $rejected = $true }
if (-not $rejected) { throw 'Falhou: pacote malicioso.' }
# Vetor público calculado independentemente com Python hmac.digest, não é credencial.
function Read-Host { param($Prompt, [switch]$AsSecureString) ConvertTo-SecureString ('0' * 64) -AsPlainText -Force }
try {
    $sms = & (Join-Path $PSScriptRoot 'New-SmsCommand.ps1') -Command STATUS -Counter 1
    if ($sms -ne 'S1|1|STATUS|67bc5c33d6671c2be9d377cf7a08ab2a03c738ee73241748e7621c6a88a212b8') { throw 'Falhou: vetor HMAC SMS.' }
} finally { Remove-Item -LiteralPath Function:\Read-Host }
Get-ChildItem -LiteralPath $PSScriptRoot -Filter '*.ps1' | ForEach-Object {
    $tokens = $null; $errors = $null
    [System.Management.Automation.Language.Parser]::ParseFile($_.FullName, [ref]$tokens, [ref]$errors) | Out-Null
    if ($errors.Count) { throw "Sintaxe inválida em $($_.Name): $errors" }
}
Write-Output 'APROVADO: parser PowerShell, estado de permissões, validação de pacote e vetor HMAC SMS. ADB físico não testado.'

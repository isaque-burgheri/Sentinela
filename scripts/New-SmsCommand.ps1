<#
.SYNOPSIS
Gera SMS S1 autenticado, sem enviar. Nunca armazena a chave em arquivo.
.EXAMPLE
.\scripts\New-SmsCommand.ps1 -Command BLOQUEAR -Counter 1
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidateSet('ROUBADO','ESCANDALO','LOCALIZAR','BLOQUEAR','STATUS','SILENCIO','SOS','PARAR')]
    [string]$Command,
    [Parameter(Mandatory)]
    [ValidateRange(1, [long]::MaxValue)]
    [long]$Counter
)
$ErrorActionPreference = 'Stop'
$secret = Read-Host 'Chave individual do contato (64 caracteres hexadecimais)' -AsSecureString
$pointer = [IntPtr]::Zero
$keyBytes = $null
$mac = $null
try {
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secret)
    $plain = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    if ($plain -notmatch '^[0-9a-fA-F]{64}$') { throw 'Chave inválida: esperados 32 bytes em hexadecimal.' }
    $keyBytes = New-Object byte[] 32
    for ($index = 0; $index -lt 32; $index++) { $keyBytes[$index] = [Convert]::ToByte($plain.Substring($index * 2, 2), 16) }
    $payload = "S1|$Counter|$Command"
    $mac = [Security.Cryptography.HMACSHA256]::new($keyBytes)
    $tag = ($mac.ComputeHash([Text.Encoding]::UTF8.GetBytes($payload)) | ForEach-Object { $_.ToString('x2') }) -join ''
    Write-Output "$payload|$tag"
} finally {
    if ($mac) { $mac.Dispose() }
    if ($keyBytes) { [Array]::Clear($keyBytes, 0, $keyBytes.Length) }
    if ($pointer -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer) }
    $plain = $null
    $secret.Dispose()
}

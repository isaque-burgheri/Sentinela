[CmdletBinding()]
param(
    [string]$AndroidPlayer='D:\Unity\6000.3.28f1\Editor\Data\PlaybackEngines\AndroidPlayer',
    [string]$JdkPath,
    [string]$SdkPath,
    [string]$TempPath='C:\gtmp',
    [switch]$Release,
    [switch]$SkipLint
)
$ErrorActionPreference='Stop'
$project=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\android'))
if(-not $JdkPath) { $JdkPath=Join-Path $AndroidPlayer 'OpenJDK' }
if(-not $SdkPath) { $SdkPath=Join-Path $AndroidPlayer 'SDK' }
foreach($required in @((Join-Path $JdkPath 'bin\java.exe'),(Join-Path $SdkPath 'platforms\android-36\android.jar'),(Join-Path $SdkPath 'build-tools\36.0.0\apksigner.bat'))) {
    if(-not (Test-Path -LiteralPath $required)) {throw "Ferramenta ausente: $required"}
}
# Lint antigo não reconhece o diretório android-37.0 da Unity. Reutiliza somente
# os pacotes exigidos por este projeto via junctions, sem modificar o SDK original.
if(Test-Path -LiteralPath (Join-Path $SdkPath 'platforms\android-37.0')) {
    $sourceSdk=[IO.Path]::GetFullPath($SdkPath)
    $projection=Join-Path $env:LOCALAPPDATA 'Sentinela\sdk-api36'
    New-Item -ItemType Directory -Force -Path (Join-Path $projection 'platforms'),(Join-Path $projection 'build-tools') | Out-Null
    foreach($part in @('platforms\android-36','build-tools\36.0.0','platform-tools','licenses')) {
        $source=Join-Path $sourceSdk $part;$link=Join-Path $projection $part
        if(Test-Path -LiteralPath $source) {
            if(-not (Test-Path -LiteralPath $link)) {New-Item -ItemType Junction -Path $link -Target $source | Out-Null}
            elseif((Get-Item -LiteralPath $link).Target -ne $source) {throw "SDK isolado aponta para outra origem: $link"}
        }
    }
    $SdkPath=$projection
    Write-Host 'SDK API36 isolado por junctions: lint habilitado, SDK Unity preservado.'
}
$old=@{}
foreach($name in @('JAVA_HOME','ANDROID_HOME','ANDROID_SDK_ROOT','TEMP','TMP','SENTINELA_KEYSTORE','SENTINELA_STORE_PASSWORD','SENTINELA_KEY_PASSWORD')) { $old[$name]=[Environment]::GetEnvironmentVariable($name,'Process') }
try {
    New-Item -ItemType Directory -Force -Path $TempPath | Out-Null
    $env:JAVA_HOME=$JdkPath;$env:ANDROID_HOME=$SdkPath;$env:ANDROID_SDK_ROOT=$SdkPath;$env:TEMP=$TempPath;$env:TMP=$TempPath
    [IO.File]::WriteAllText((Join-Path $project 'local.properties'),('sdk.dir='+$SdkPath.Replace('\','/').Replace(':','\:')),[Text.UTF8Encoding]::new($false))
    if($Release) {
        $private=Join-Path $env:LOCALAPPDATA 'Sentinela\signing'
        New-Item -ItemType Directory -Force -Path $private | Out-Null
        $keyFile=Join-Path $private 'sentinela.jks'
        $credentialFile=Join-Path $private 'credential.xml'
        if(-not (Test-Path -LiteralPath $keyFile)) {
            if(Test-Path -LiteralPath $credentialFile) {throw 'Credencial existente sem chave: restaure seu backup antes de continuar.'}
            $random=New-Object byte[] 32;[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($random)
            $password=[Convert]::ToBase64String($random)
            $credential=[pscredential]::new('sentinela',(ConvertTo-SecureString $password -AsPlainText -Force))
            $credential | Export-Clixml -LiteralPath $credentialFile
            $env:SENTINELA_STORE_PASSWORD=$password;$env:SENTINELA_KEY_PASSWORD=$password
            & (Join-Path $JdkPath 'bin\keytool.exe') -genkeypair -keystore $keyFile -alias sentinela -keyalg RSA -keysize 3072 -validity 10000 -storetype PKCS12 -storepass:env SENTINELA_STORE_PASSWORD -keypass:env SENTINELA_KEY_PASSWORD -dname 'CN=SENTINELA Personal,OU=Personal,O=SENTINELA,C=BR'
            if($LASTEXITCODE -ne 0) {throw 'Falha ao criar chave de assinatura; preserve a pasta privada para diagnóstico.'}
        } else {
            if(-not (Test-Path -LiteralPath $credentialFile)) {throw "Credencial DPAPI ausente: $credentialFile"}
            $credential=Import-Clixml -LiteralPath $credentialFile
            $env:SENTINELA_STORE_PASSWORD=$credential.GetNetworkCredential().Password
            $env:SENTINELA_KEY_PASSWORD=$env:SENTINELA_STORE_PASSWORD
        }
        $env:SENTINELA_KEYSTORE=$keyFile
        Write-Host 'Assinatura pessoal armazenada fora do repositório. Faça backup privado da chave e da senha; DPAPI depende deste usuário Windows.'
    }
    $tasks=@(':app:assembleDebug',':app:testDebugUnitTest')
    if($Release) { $tasks += ':app:assembleRelease' }
    if(-not $SkipLint) { $tasks += ':app:lintDebug' }
    $arguments=$tasks+@('--no-daemon','-Pandroid.builder.sdkDownload=false')
    if($SkipLint) { $arguments += @('-x','lintVitalAnalyzeRelease','-x','lintVitalReportRelease','-x','lintVitalRelease') }
    Push-Location $project
    try { & .\gradlew.bat @arguments; if($LASTEXITCODE -ne 0) {throw "Gradle falhou: $LASTEXITCODE"} } finally { Pop-Location }
    $out=[IO.Path]::GetFullPath((Join-Path $project '..\releases'))
    New-Item -ItemType Directory -Force -Path $out | Out-Null
    Copy-Item -LiteralPath (Join-Path $project 'app\build\outputs\apk\debug\app-debug.apk') -Destination (Join-Path $out 'sentinela-0.1.0-debug.apk')
    if($Release) {
        $apk=Join-Path $project 'app\build\outputs\apk\release\app-release.apk'
        & (Join-Path $SdkPath 'build-tools\36.0.0\apksigner.bat') verify --verbose $apk
        if($LASTEXITCODE -ne 0) {throw 'Verificação da assinatura falhou.'}
        Copy-Item -LiteralPath $apk -Destination (Join-Path $out 'sentinela-0.1.0-personal.apk')
    }
    Get-ChildItem -LiteralPath $out -Filter '*.apk' | Get-FileHash -Algorithm SHA256 | ForEach-Object { "$($_.Hash.ToLower())  $([IO.Path]::GetFileName($_.Path))" } | Set-Content -LiteralPath (Join-Path $out 'SHA256SUMS-android.txt') -Encoding ASCII
} finally {
    foreach($name in $old.Keys) { [Environment]::SetEnvironmentVariable($name,$old[$name],'Process') }
    $password=$null;$credential=$null
}

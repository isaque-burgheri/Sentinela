# Executar com Windows PowerShell 5.1; gera a voz local alternativa em pt-BR.
$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.Speech
$speaker=New-Object System.Speech.Synthesis.SpeechSynthesizer
try {
    $voice=$speaker.GetInstalledVoices() | Where-Object { $_.VoiceInfo.Culture.Name -eq 'pt-BR' } | Select-Object -First 1
    if(-not $voice) { throw 'Instale uma voz pt-BR do Windows antes de regenerar o áudio.' }
    $speaker.SelectVoice($voice.VoiceInfo.Name)
    $target=Join-Path $PSScriptRoot '..\android\app\src\main\res\raw\warning.wav'
    $speaker.SetOutputToWaveFile([IO.Path]::GetFullPath($target))
    $speaker.Speak('ATENÇÃO! ESTE CELULAR FOI ROUBADO! ESTE APARELHO ESTÁ SENDO RASTREADO!')
} finally { $speaker.Dispose() }

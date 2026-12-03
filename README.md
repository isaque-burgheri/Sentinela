# SENTINELA

Sistema antifurto pessoal para Android 16 e ESP32-C3, com aplicativo Kotlin/Compose, chaveiro BLE, backend Python/SQLite, painel web e ferramentas PowerShell. Versão experimental com componentes funcionais, ainda sem validação física. O estado real das entregas está em [docs/PROGRESS.md](docs/PROGRESS.md) e os requisitos parciais em [docs/IMPLEMENTATION_STATUS.md](docs/IMPLEMENTATION_STATUS.md).

Dispositivo prioritário informado: POCO X8 Pro, 2511FPC34G, HyperOS 3.0.309.0, sem root e bootloader bloqueado. Nenhum recurso pressupõe privilégios de sistema, sobrevivência a force-stop/formatação ou prevenção garantida de furto.

## Começar

1. Leia [viabilidade](docs/FEASIBILITY.md), [capacidades/permissões](docs/CAPABILITIES.md) e [segurança](SECURITY.md).
2. Siga [instalação](docs/INSTALLATION.md), [manual de uso](docs/USER_GUIDE.md) e [ferramentas ADB](docs/ADB.md).
3. Confira [hardware](hardware/) e [firmware](firmware/) antes de alimentar/montar a placa.
4. Execute primeiro simulação e depois o [plano de testes](docs/TEST_REPORT.md), com contato autorizado.

```powershell
# Testes das ferramentas locais, sem smartphone
.\scripts\Test-AdbTools.ps1
# Debug, testes JVM e lint; -Release acrescenta APK pessoal assinado
.\scripts\Build-Android.ps1 -Release
# Descoberta ADB e diagnóstico de dispositivo autorizado
.\scripts\Android.ps1 -Action Diagnose
```

## Estrutura

| Pasta | Conteúdo |
|---|---|
| `android/` | Aplicativo nativo e testes de domínio |
| `firmware/` | Projeto PlatformIO para ESP32-C3 |
| `backend/` | Autenticação, telemetria e fila de comandos |
| `web/` | Painel responsivo conectado à API |
| `hardware/` | Componentes, alimentação, pinagem e montagem |
| `scripts/` | Build/instalação/diagnóstico conforme arquivos disponíveis |
| `tests/` | Testes automatizados complementares |
| `docs/` | [Especificação integral](docs/SPECIFICATION.md), [decisões](docs/DECISIONS.md), [ameaças](docs/THREAT_MODEL.md), manuais e [roadmap](docs/ROADMAP.md) |
| `releases/` | Artefatos efetivamente gerados e seus relatórios; nunca chaves privadas |

Comandos remotos distinguem pendente, recebido, executado, falha e expirado. Não há sucesso antes do retorno do aparelho. VINGANCA é restrito ao proprietário, com duas etapas, e não apaga nem danifica o dispositivo. Apagamento definitivo e FRP permanecem nas [ferramentas oficiais](docs/NATIVE_PROTECTIONS.md).

Limites atuais: CDM/OTA/PDF direto e alertas por internet a contatos pendentes; retomada do serviço é manual; simulação pura de estados/canais não substitui ensaio físico. Contatos web e SMS Android são independentes. O mapa externo é opcional e compartilha a leitura com OSM somente ao carregar. Chave de assinatura pessoal e credencial DPAPI ficam em `%LOCALAPPDATA%\Sentinela\signing`, fora do Git.

Não publique tokens, chaves BLE/SMS, banco pessoal, localização ou relatórios sem revisão. Para continuação, leia primeiro `AGENTS.md` e `docs/PROGRESS.md`. Mudanças em [CHANGELOG.md](CHANGELOG.md).

Backup criptografado da assinatura e instrucoes de recuperacao em [recovery/README.md](recovery/README.md). Exige a senha de recuperacao guardada separadamente pelo proprietario.

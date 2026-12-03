# Validação firmware

Compilação Windows em 2026-12-02: **APROVADA**, `python -m platformio run`.
PlatformIO Core 6.2.0; espressif32 6.12.0; Arduino ESP32 2.0.17;
NimBLE-Arduino 2.3.6; toolchain RISC-V 8.4.0+2021r2-patch5.
RAM estática 23.388 de 327.680 bytes (7,1%); flash 501.544 de 1.310.720 bytes
(38,3%). Primeiro build com download levou 344,92 s. Artefatos em `dist/`.

| Ensaio | Resultado |
|---|---|
| Compilação C++/link/geração binário ESP32-C3 | Aprovado |
| Revisão do contrato e vetores HMAC de referência | Realizada; execução no ESP não testada |
| Portas seriais locais | Só COM1 ACPI genérica; ESP32 não identificado |
| Gravação/reinício/USB do Super Mini real | Necessita validação física |
| Pareamento/cifra BLE com Android16/HyperOS3 | Necessita validação física |
| Resistência a replay/MAC inválido/contadores no hardware | Necessita validação física |
| Comandos e confirmação após execução Android | Necessita validação física |
| Gestos/debounce/vibração/LED | Necessita validação física |
| Desconexão/heartbeat/retorno da conexão | Necessita validação física |
| ADC, alimentação e terminação de carga | Necessita validação física |
| Autonomia, alcance em trem, falso positivo, caixa | Necessita validação física |

Vetores `test-vectors.json` foram gerados por Python HMAC-SHA256 para conferir a
implementação cliente. Não são teste executado da pilha BLE nem do firmware no chip.
Não declarar firmware validado em campo com base na compilação.

Atualização por USB via PlatformIO usa os offsets corretos do perfil e preserva NVS
normalmente; backup/reprovisionamento deve ser planejado. `firmware.bin` isolado é
imagem do aplicativo, não imagem completa a gravar no offset zero.

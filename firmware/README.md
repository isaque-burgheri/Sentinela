# Firmware SENTINELA C3

Implementação Arduino C++/NimBLE para ESP32-C3 Super Mini. Perfil de compilação
`esp32-c3-devkitm-1`, flash 4 MB: conferir a revisão e memória da placa adquirida.
Firmware experimental: compilação não equivale a validação de rádio ou autonomia.

## Compilar e gravar

```powershell
python -m pip install --user platformio==6.2.0
Set-Location C:\Sentinela\firmware
python -m platformio run
python -m platformio device list
python -m platformio run --target upload --upload-port COM7
python -m platformio device monitor --port COM7 --baud 115200
```

Substituir COM7 pela porta identificada. Não gravar COM1 genérica sem identificação.
O ESP32 pode exigir BOOT pressionado ao conectar USB; usar o botão BOOT da placa
apenas para download, distinto do botão externo GPIO4. A saída principal fica em
`.pio/build/sentinela-c3/firmware.bin`; o upload PlatformIO grava também bootloader
e partições nos endereços corretos. Não gravar somente esse binário no endereço 0.
Não há atualização OTA nesta versão; atualização física autenticada por posse USB.
Gravação por USB pode substituir firmware; não habilitamos eFuses irreversíveis.

## Provisionar e revogar

Gerar uma chave **única por acessório** de 32 bytes por gerador criptográfico local.
Manter a chave fora de Git, histórico do terminal e relatórios. Pressionar o botão
externo GPIO4 e enviar pelo terminal USB uma linha:

```text
KEY <64 caracteres hexadecimais minúsculos>
```

O firmware não ecoa a chave, grava NVS e reinicia. Antes de provisionar não anuncia
BLE. O Android recebe o mesmo segredo por configuração local autenticada. O firmware
não imprime chave, não possui chave padrão, não provisiona pela rádio. Para revogar,
pressionar GPIO4 e enviar `REVOKE`: remove chave e vínculos BLE. Remover também a
chave e associação no Android. Troca de celular pode exigir apagar vínculo anterior.
O dispositivo não usa endereço MAC como autenticação.

A NVS não está cifrada neste build: extração física do ESP32 está fora da proteção
oferecida. Flash encryption/secure boot e fabricação segura ficam para revisão de
hardware; não configurar eFuses automaticamente.

## Operação

- Um clique envia BLOQUEAR; dois cliques SOS; segurar 3 s envia ROUBADO.
- Confirmação real EXECUTED autenticada: dois pulsos de 80 ms, separados por 120 ms.
- FAILED, timeout de 30 s ou tentativa sem sessão: um pulso de 600 ms.
- Notificação transmitida não produz confirmação de sucesso.
- Android envia ARM somente quando proteção estiver armada; DISARM ao desarmar.
- Armado: sem heartbeat autenticado por três períodos, alerta a cada 10 s, máximo
  seis vezes até receber heartbeat. Desconexão breve não é tratada como roubo.
- Configuração de gestos persiste NVS. Armamento não persiste após reinício: requer
  reconexão do Android, evitando alerta falso ao instalar/alimentar o chaveiro.
- Heartbeat padrão 5 s, conexão solicita intervalo 100–200 ms e latência 4;
  negociação final depende do Android. Rádio -6 dBm, sem Wi-Fi e sem deep sleep.
  Deep sleep desconectaria BLE; economia final exige medição e ajustes de hardware.
- Bateria: divisor 100k/100k + 100nF, ADC GPIO0; telemetria em mV estimados, sem
  porcentagem inventada. É necessário montar e calibrar o divisor. Ver hardware/.

## Protocolo interoperável v1

UUID serviço `6c550001-8d6e-4c68-9f45-7b0000000001`; RX escrita
`6c550002-8d6e-4c68-9f45-7b0000000001`; TX leitura/notificação
`6c550003-8d6e-4c68-9f45-7b0000000001`.

BLE Secure Connections Just Works com bonding e característica cifrada. Just Works
não autentica identidade nem impede MITM por si só: HMAC e segredo físico são
obrigatórios. Android deve parear, negociar MTU 247, habilitar CCCD e ler TX. Sem
MTU suficiente, falha fechada; não fragmenta comandos. Mensagens ASCII, sem newline.
Cada mensagem termina `|` + HMAC-SHA256 de todos os bytes anteriores, hex minúsculo,
chave binária de 32 bytes. Não assinar representação textual da chave.

```text
TX HELLO|<serverNonce32hex>|<hmac>
RX AUTH|<serverNonce32hex>|<clientNonce32hex>|<hmac>
TX READY|<serverNonce32hex>.<clientNonce32hex>|<hmac>
TX F|<session>|<counter>|<command>|<hmac>
RX C|<session>|<counter>|<command>|<hmac>
```

Nonce servidor vem de `esp_fill_random`, 128 bits novo a cada conexão; cliente deve
gerar 128 bits criptográficos. Sessão só autentica uma vez por conexão. Contadores
uint32 decimais, sem zeros à esquerda, iniciam em 1 por direção e aumentam; aceitar
lacunas, rejeitar repetidos/menores. Sessão nova invalida mensagens antigas mesmo
após reinício. Antes de overflow abrir nova sessão. Limite 244 bytes/frame; oito
falhas de validação encerram conexão. Fila de entrada limitada a 12 frames e de ACK
a oito comandos para reduzir uso de memória. Há risco residual de negação de serviço
por rádio/pares hostis; não representa proteção anti-jamming.
HMAC também não impede retransmissão transparente em tempo real por um relay;
conexão autenticada não comprova distância física. RSSI sozinho não comprova furto.

Firmware envia `HB`, `BATTERY:<mV>`, `BLOQUEAR`, `SOS`, `ROUBADO` e gestos configurados.
Android envia:

| Comando C | Efeito |
|---|---|
| HB | Renova heartbeat autenticado |
| ARM / DISARM | Ativa/desativa alerta de separação local; responde ARMED/DISARMED |
| ACK:42:EXECUTED | Confirma execução real do comando firmware contador 42 |
| ACK:42:FAILED | Confirma falha do comando; sem sinal de sucesso |
| CONFIG:5000:3000:400:BLOQUEAR:SOS:ROUBADO | heartbeat/hold/double em ms, gestos; responde CONFIGURED |

CONFIG aceita heartbeat 2000–30000, hold 1000–10000, double 200–1000 ms e gestos
BLOQUEAR/SOS/ROUBADO/STATUS/ESCANDALO/SILENCIO/NONE. VINGANCA não pode ser gesto.
ACK só após executar a ação no Android, jamais ao receber frame; comando desconhecido,
permissão ausente ou serviço impedido produz FAILED. HB, BATTERY e respostas de
configuração não requerem ACK. Bateria é emitida na autenticação e a cada 12 HB.

## Validação pendente em bancada

Testar alimentação limitada, LED e driver motor antes do pack; ADC calibrado com
multímetro; click/double/hold; vínculo cifrado; chave incorreta; replay mesma sessão
e após reconectar; ACK falso sem HMAC; sinal de ACK real; perda de rádio; reconexão;
ESP reiniciado; telefone em Doze/tela bloqueada; consumo em todos os estados.
Nenhum desses ensaios físicos foi declarado aprovado.

Referências: [NimBLE Arduino](https://github.com/h2zero/NimBLE-Arduino),
[PlatformIO board](https://docs.platformio.org/en/latest/boards/espressif32/esp32-c3-devkitm-1.html),
[Espressif pinagem](https://docs.espressif.com/projects/esp-hardware-design-guidelines/en/latest/esp32c3/schematic-checklist.html).

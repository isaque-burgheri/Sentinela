# Instalação e preparação

## Pré-requisitos

Windows com Git e Python 3.12+, JDK compatível, SDK Android API 36/build-tools 36.0.0/platform-tools, distribuição Gradle 8.11.1 e PlatformIO para firmware. O ambiente atual pode reutilizar JDK/SDK da Unity em `D:\Unity\6000.3.28f1\Editor\Data\PlaybackEngines\AndroidPlayer\`; não é necessário instalar Android Studio. `android/local.properties` é configuração local e não deve ser commitido.

Use `scripts/Build-Android.ps1` e confira os resultados em `docs/PROGRESS.md`:

```powershell
.\scripts\Build-Android.ps1
.\scripts\Build-Android.ps1 -Release
# Para outro ambiente, informar os caminhos locais reais:
.\scripts\Build-Android.ps1 -JdkPath 'D:\seu-jdk' -SdkPath 'D:\seu-sdk'
```

O primeiro comando compila debug, executa testes JVM e lint. `-Release` acrescenta APK pessoal assinado e verifica a assinatura. Os arquivos copiados são `releases/sentinela-0.1.0-debug.apk`, `releases/sentinela-0.1.0-personal.apk` e `SHA256SUMS-android.txt`, quando as respectivas tarefas terminam com sucesso. `-SkipLint` é uma opção diagnóstica: não considerar build com essa opção como lint aprovado.

O script configura temporários de processo em `C:\gtmp` por padrão e restaura as variáveis ao terminar. Ao encontrar o diretório incompatível `platforms/android-37.0` da Unity, cria uma projeção SDK API 36 por junctions em `%LOCALAPPDATA%\Sentinela\sdk-api36`, mantendo o lint habilitado e preservando os pacotes originais da Unity. Não apaga nem renomeia o SDK compartilhado. `android/local.properties` passa a apontar para a projeção local.

Na primeira execução `-Release`, a chave pessoal é criada em `%LOCALAPPDATA%\Sentinela\signing\sentinela.jks`; a senha aleatória é protegida por DPAPI no `credential.xml` irmão. Esses arquivos não ficam no Git. **A proteção DPAPI depende deste usuário e computador Windows**: copiar somente o XML não assegura recuperação em outro sistema. Guarde backup privado da chave e da senha recuperável por procedimento seguro antes de depender das atualizações. Não publique a pasta de assinatura nem registre a senha em logs.

## Android

1. Execute o build acima. A assinatura debug é própria para desenvolvimento; o APK pessoal usa a chave persistente fora do repositório.
2. Ative depuração USB no POCO e autorize este computador. Execute `scripts/Android.ps1 -Action Diagnose`; confirme modelo, Android e bootloader. O script recusa zero ou vários aparelhos não selecionados.
3. Instale o APK efetivamente gerado com `-Action Install -Apk CAMINHO`. O script usa `adb install -r`, preserva dados e não concede todas as permissões automaticamente.
4. Abra SENTINELA no celular. Conceda notificações, Bluetooth e localização durante uso; depois localização em segundo plano se for utilizar rastreamento. Confira cada acesso na matriz.
5. Ative administração de dispositivo para **bloqueio de tela** quando solicitado. Não configure Device Owner nem redefina o aparelho.
6. Para SMS, conceda separadamente SEND_SMS/RECEIVE_SMS quando aceitas pelo instalador/ROM. Verifique o estado real; falta de permissão deve aparecer como falha, não sucesso.
7. Configure inicialização em segundo plano e bateria nas telas HyperOS disponíveis. Isso não garante execução contínua. Nesta versão o serviço é iniciado pelo proprietário na tela inicial, com Bluetooth autorizado; usa `START_NOT_STICKY`. Após reboot, a notificação orienta abrir o app para retomar. CDM/CompanionDeviceService foram avaliados, mas ainda não estão implementados. Não altere proteções nativas.
8. Cadastre um único contato que autorizou testes; provisionar chave individual, nunca compartilhada em mensagem de emergência.
9. Em Configurações, use a busca BLE de 15 s para localizar o serviço SENTINELA e selecione o acessório fisicamente provisionado; o endereço não substitui a chave. Edite gestos/tempos, salve autenticado e confira CONFIGURED no histórico. Configure backend somente com credenciais próprias. Execute simulação, teste de alarme curto e depois testes reais controlados.

Configure limites de SMS antes de testar: padrão 6 segmentos por mensagem e 30 por dia UTC, intervalos 1–10 e 1–200. A reserva ocorre antes da chamada ao modem; envio falho pode consumir orçamento. Texto pode ser reduzido e gerar evento `sms_truncated`. Não há repetição/backup de SMS automáticos. Isso limita submissões e não determina tarifas da operadora.

Os exemplos detalhados e a reversão por diário estão em [ADB.md](ADB.md). Nunca substituir a chave de uma instalação sem avaliar a impossibilidade de atualização compatível. Uma atualização com assinatura diferente falha; não desinstalar automaticamente, pois apagaria dados.

### Áudio offline

O APK contém sirene e `warning.wav` com a mensagem padrão em português brasileiro. O Android tenta uma voz TTS local; na ausência/falha, reproduz esse WAV. Para regenerar o aviso no Windows com uma voz SAPI pt-BR instalada, execute **Windows PowerShell 5.1**:

```powershell
powershell.exe -NoProfile -File .\scripts\Generate-Audio.ps1
```

No ambiente de geração foi utilizada a voz Maria pt-BR. O script seleciona a primeira voz pt-BR disponível; falha explicitamente quando nenhuma está instalada. A personalização da mensagem vale para TTS; o fallback WAV incorporado continua com o texto padrão até nova geração e compilação do APK. Não precisa de internet no celular para o fallback. Os volumes anteriores são persistidos cifrados antes da elevação e restaurados no encerramento normal ou ao abrir o app depois de uma queda; não há restauração enquanto o processo estiver morto.

## ESP32-C3

Instale PlatformIO, abra `firmware/` e compile o ambiente definido em `platformio.ini`. Confira instruções, pinos e comandos de provisionamento nos arquivos de firmware/hardware. Carregue pela porta USB correta somente após identificar fisicamente a placa. Não gravar em outro dispositivo serial por suposição.

Provisione segredo exclusivo por conexão física, guarde no Android com Keystore e confirme revogação/repareamento. Não usar MAC ou nome de anúncio como autenticação. O ESP32 não confirma execução apenas porque enviou um pacote. Ensaios de bateria exigem circuito de carga/proteção externo adequado e medição de consumo real.

## Backend e painel

Siga [backend/README.md](../backend/README.md) para inicialização local, geração de credenciais e execução:

```powershell
python -m backend.server init
python -m backend.server serve
```

Abra `http://127.0.0.1:8765` somente no computador local. Use senha longa exclusiva e guarde os códigos de recuperação fora do telefone. O token do dispositivo é diferente da senha da conta. Não os envie a terceiros nem salve em código.

Para acesso de qualquer navegador, hospede o backend atrás de HTTPS com domínio/túnel e proxy configurados. O celular inicia conexões de saída; não precisa IP fixo ou portas abertas. Não exponha o servidor HTTP de desenvolvimento diretamente à internet. Endereço HTTPS e credenciais reais dependem da escolha/conta do proprietário; não estão provisionados por esta documentação.

Em computador emprestado: não salvar senha, não marcar acesso persistente e encerrar sessão. Códigos de recuperação são individuais e de uso único conforme implementação. Faça backup privado do banco e guarde credenciais de recuperação separadamente. Teste uma recuperação antes de depender do painel.

Contatos cadastrados no painel ainda são independentes do cadastro SMS Android: cadastre/revogue também no aplicativo. O mapa OSM só carrega ao pressionar o botão e então envia as coordenadas ao serviço externo; o link Google Maps também compartilha a leitura ao ser aberto. Exportação real é JSON; não há geração direta de PDF nem envio alternativo de alertas pela internet aos contatos. O painel recebe os eventos sincronizados, o que não equivale a notificá-los.

## Antes de uso pessoal

Complete [TEST_REPORT.md](TEST_REPORT.md), confirme limites SMS/dual SIM, meça autonomia e valide tela bloqueada/Doze/reboot na ROM real. Configure [proteções oficiais](NATIVE_PROTECTIONS.md). Nunca trate builds ou testes no computador como aprovação desses ensaios.

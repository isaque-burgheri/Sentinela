# Manual do proprietário

Consulte `PROGRESS.md` para resultados de build/testes e [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md) para os requisitos implementados e pendentes. A versão é experimental e ainda exige ensaio físico. A detecção significa afastamento provável; não confirma furto ou agressão.

As telas atuais são Início, Configurações, Contatos, Histórico, Simulação e Permissões. Elas concentram vários controles previstos; ainda não existem todas as telas especializadas da especificação.

## Preparação

Cadastre contatos que aceitaram participar, defina permissões por contato e guarde credenciais/códigos de recuperação fora do telefone. Teste envio para um único contato antes de armar. Configure a associação BLE e confira bateria do chaveiro. Configure SIM e limites de SMS; mensagens longas podem gerar múltiplas cobranças.

Conceda apenas os acessos necessários, confira bloqueio de tela e faça uma simulação. No Início, autorize Bluetooth/notificações, inicie o monitoramento autenticado e conecte o ESP32 antes de armar. O armamento verifica a sessão autenticada em execução, não apenas um status antigo salvo. O serviço não reinicia sozinho após encerramento; ao reiniciar o celular, abra o app e retome manualmente. Ainda não há associação por CompanionDeviceManager. Em Configurações, “Buscar ESP32 provisionado por 15s” procura o UUID de serviço SENTINELA e permite selecionar o endereço; a chave física continua obrigatória e autentica o acessório.

Escândalo automático começa desligado. Ative-o conscientemente se adequado ao seu contexto. Sirene e lanterna consomem energia e podem aumentar risco em uma ocorrência violenta. O alarme tem duração configurável entre 5 e 300 segundos; não é sirene infinita. O flash alterna a cada segundo, com um ciclo de dois segundos, e há cortes por bateria/temperatura; medições de segurança física ainda estão pendentes.

## Estados

| Estado | Significado |
|---|---|
| DESARMADO | Detecção automática desabilitada; não significa que todos os testes/comandos estejam impedidos. |
| PROTEGIDO | Monitoramento armado; depende de conexão, permissões e execução do app. |
| AFASTAMENTO_SUSPEITO | Falha persistente em análise; bloqueio/última leitura conforme disponibilidade. |
| CONTAGEM_REGRESSIVA | Prazo inicial de 30 s, configurável; cancelamento requer autenticação. |
| ROUBADO | Protocolo antifurto ativado; falhas individuais podem impedir efeitos. |
| SOS | Alerta de possível emergência; não comprova agressão. |
| VINGANCA | Protocolo mestre do proprietário; reforço e duas etapas, sem dano/apagamento. |
| RECUPERADO | Ocorrência encerrada de forma autorizada; preservar e revisar registros. |
| SIMULACAO | Estado previsto no domínio; a tela atual faz avaliações isoladas sem persistir esse estado nem executar efeitos reais. Teste real de alarme é ação separada. |

Armar, cancelar suspeita e recuperar exigem autenticação local por credencial/biometria conforme suporte do aparelho. Reaproximar o chaveiro não é autenticação suficiente para encerrar ocorrência. Comando que depende de permissão pode registrar falha mesmo com estado de protocolo atualizado; leia o resultado completo.

## Chaveiro

Configuração inicial: um clique bloqueia, dois cliques solicitam SOS, segurar 3 s solicita ROUBADO. Em Configurações é possível editar os três gestos e os tempos: pressão longa de 1.000–10.000 ms e janela de clique duplo de 200–1.000 ms. Os comandos aceitos são BLOQUEAR, SOS, ROUBADO, STATUS, ESCANDALO, SILENCIO e NONE. A configuração é enviada por CONFIG autenticado com heartbeat de 5 s. Confira a confirmação CONFIGURED no histórico; salvar campos sozinho não comprova aplicação física. Consulte confirmação LED/vibração no manual do firmware: tentativa de envio é diferente de confirmação Android de execução. Se o smartphone está desligado, app parado ou link indisponível, não há confirmação real. VINGANCA não é permitido como gesto físico.

Se o celular se afastar, o chaveiro alerta conforme energia/conexão. O app usa tolerância e contagem para reduzir falsos positivos. Cancele autenticado se estiver com o telefone e tudo estiver seguro; não desative proteção automaticamente por RSSI alto. Bateria esgotada e interferência precisam de diagnóstico, não de afirmação de furto.

## SMS e painel

Texto simples `BLOQUEAR` de um número conhecido não é autorização suficiente. O formato implementado é `S1|CONTADOR|COMANDO|HMAC`, sem espaços ou quebra de linha. HMAC é SHA-256 em hexadecimal minúsculo sobre os bytes UTF-8 de `S1|CONTADOR|COMANDO`, usando a chave exclusiva de 32 bytes daquele contato. O contador deve ser inteiro positivo estritamente maior que o último aceito; uma mensagem válida pode ser consumida mesmo se o efeito falhar, portanto use novo contador ao tentar novamente.

O helper gera a mensagem localmente, pede a chave sem exibi-la e **não envia SMS**:

```powershell
.\scripts\New-SmsCommand.ps1 -Command BLOQUEAR -Counter 1
```

Copie o resultado para o aplicativo SMS do contato autorizado e envie ao SIM do telefone protegido. Guarde o próximo contador de forma segura; comandos fora de ordem podem ser rejeitados. Depois de restaurar backups/recadastrar contatos, revogue a chave anterior e provisione outra para evitar voltar ao contador de um segredo antigo.

A chave é digitada no prompt protegido do helper, sem argumento de linha de comando ou arquivo. Ainda passa pela memória local durante o HMAC; use computador confiável. Cada contato cadastrado no aplicativo aceita até seis tentativas de comando por minuto. Alertas automáticos são limitados a um lote a cada cinco minutos, para até dez contatos cadastrados; respostas válidas também podem gerar SMS.

Em Configurações, o limite padrão é **6 segmentos por mensagem e 30 segmentos por dia UTC**, configuráveis respectivamente entre 1–10 e 1–200. O orçamento é reservado antes da chamada ao modem; falhas também podem consumi-lo e não há repetição automática. Mensagens que excederem o limite individual são reduzidas preservando o início, com evento `sms_truncated`; o final, incluindo instruções secundárias, pode ficar de fora. Revise o texto e o histórico nos testes. A virada do orçamento diário segue UTC, não o horário local.

Operadora pode cobrar por **segmento**, principalmente com acentos e textos longos. Esses limites controlam submissões do aplicativo, não a tarifação da operadora. Registro “submetido ao modem” não confirma envio pela rede; o resultado posterior aparece no histórico e não confirma leitura/entrega ao destinatário. Não há backup/reenvio automático de SMS não enviados.

Os comandos aceitos são ROUBADO, ESCANDALO, LOCALIZAR, BLOQUEAR, STATUS, SILENCIO, SOS e PARAR, sujeitos à lista de permissões do contato. VINGANCA não é aceito por SMS nesta versão; usa fluxo exclusivo reforçado do proprietário.

SILENCIO desativa som/lanterna mantendo proteção. PARAR encerra protocolo apenas se o contato/canal tiver autorização. Nunca inclua senha permanente em SMS de alerta. Confira horário e precisão: a última localização pode ser antiga; ausência de GPS/rede não cria uma leitura atual.

No painel, “pendente/enviado” significa fila no servidor. “Recebido” indica chegada ao dispositivo. “Executado” depende da confirmação real; “falha” pode ocorrer por permissões/restrições. “Expirado” não deve executar ao reconectar. Sem internet, o painel não controla o celular; SMS pode continuar somente com SIM, sinal e permissões.

Contatos do painel **não sincronizam** chaves/permissões com o aplicativo; mantenha ambos os cadastros conforme o uso. Eventos aparecem no painel quando o telefone sincroniza, mas ainda não há alerta alternativo por internet enviado aos contatos. A frequência inicial de consulta é 15 s enquanto o serviço estiver ativo, sem garantia de entrega em tempo real.

O painel mostra última leitura, precisão e horário. “Carregar mapa externo” abre um mapa OpenStreetMap com a leitura escolhida e compartilha as coordenadas com esse serviço; não carrega automaticamente ao entrar. [Formato oficial de incorporação OSM](https://wiki.openstreetmap.org/wiki/Export). O link Google Maps também compartilha as coordenadas ao ser aberto. Nenhum desses mapas cria uma localização nova.

No Histórico do aplicativo e no painel, a exportação implementada é JSON. PDF direto permanece pendente. Dados exportados deixam o armazenamento protegido do app; escolha destino privado e revise antes de compartilhar.

## Simulação e áudio

A tela Simulação aplica as regras de afastamento, contagem, ROUBADO, SOS, VINGANCA e ESCANDALO a cenários isolados, sem SMS, bloqueio ou rádio real. O módulo puro também cobre “BLE perdido” com sequência de estados, “Desconexão temporária” preservando proteção, “Sem internet” com SOS e observação do canal SMS, “Bateria baixa” sem afirmar furto e “SMS inválido” com verificação real de rejeição HMAC. A saída mostra decisões e ações previstas; não altera conectividade, bateria nem a proteção real e não substitui ensaio físico. “Ouvir sirene por 5s” é um teste físico de áudio autorizado separadamente; pode incluir voz/flash conforme configuração. O teste de envio SMS separado ainda não está implementado.

A mensagem TTS é personalizável e tenta voz local. Se indisponível, usa o áudio pt-BR incorporado com o texto padrão; personalizar TTS não regrava esse áudio. Desativação usa autenticação e SILENCIO; o término por prazo/limite térmico é automático. Antes de elevar o volume, o aplicativo guarda os valores anteriores cifrados. Eles são restaurados no encerramento normal ou na próxima abertura do aplicativo após uma interrupção abrupta. Enquanto o processo permanecer morto, a restauração não acontece; reabra o app e confira o volume.

## Ocorrência e recuperação

Vá para local seguro. Use contatos/painel e proteções oficiais. Não confronte quem estiver com o celular. Preserve relatório e siga procedimentos de boletim e bloqueio de SIM/IMEI da operadora. Os números de emergência citados na especificação são do Brasil; não enviar pedidos automáticos a serviços públicos pelo app.

VINGANCA requer proprietário seguro e confirmação em duas etapas. Ele consolida proteção/registros; apagar definitivamente continua nas ferramentas oficiais Google/Xiaomi, com possível perda do rastreamento. Depois de recuperar, autentique-se, encerre o protocolo, exporte evidências e revogue/rotacione credenciais que possam ter sido expostas.

Se fizer force-stop, reabra o app e confira o estado antes de depender dele. Após reboot, desbloqueie e confirme proteção/conexão. Reset de fábrica remove a instalação; SENTINELA não sobrevive a formatação. Desinstalação e revogação permanecem disponíveis ao proprietário nas configurações Android.

## Correção solicitada pelo proprietário — SMS simples

Decisão explícita: contatos cadastrados enviam somente STATUS, LOCALIZAR, BLOQUEAR, ESCANDALO, SILENCIO, ROUBADO ou SOS. Sem script, chave ou contador no uso comum, inclusive contatos existentes. Permissões individuais e limites permanecem. Maiúsculas/minúsculas, acentos e espaços externos são normalizados; números brasileiros são comparados integralmente com DDD. VINGANCA e PARAR não são aceitos em SMS simples. S1 assinado permanece como opção avançada. O proprietário priorizou usabilidade emergencial: SMS simples confia no número e perde autenticação criptográfica e proteção contra replay do protocolo S1; falsificação de remetente, SIM swap e comandos atrasados são limitações reais. Esta decisão substitui as instruções anteriores que exigiam assinatura para todos os SMS. Nenhum envio real de teste foi feito pelo agente.

## Modo celular sem acessório e diagnóstico RCS

A pedido do proprietário, a interface atual oculta configuração/armamento do ESP32 e não solicita Bluetooth. Serviço usa BLE somente se bleEnabled estiver explicitamente habilitado (padrão false); modo atual opera por comandos locais/SMS/web, sem detecção automática de afastamento. A captura enviada mostra mudança para Chat RCS após primeiro STATUS: mensagens RCS não geram SMS_RECEIVED e não são comandos SMS do app. O contato deve escolher enviar como SMS/MMS nesta conversa. Não é necessário alterar maiúsculas/minúsculas ou recadastrar contato. Não foi constatado defeito de repetição por esse indício; confirmar novos envios SMS reais.

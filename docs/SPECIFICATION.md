# PROJETO SENTINELA — SISTEMA ANTIFURTO INTELIGENTE

## 1. Missão

Desenvolva, do zero, um sistema antifurto avançado para Android chamado SENTINELA.

O sistema deverá prevenir furtos, detectar afastamentos involuntários, proteger informações pessoais, dificultar a utilização indevida do aparelho, alertar contatos de confiança e auxiliar na recuperação do dispositivo.

Não quero apenas uma demonstração ou protótipo visual. Quero um projeto funcional, compilável, documentado, testável e preparado para futuras expansões.

Atue como engenheiro Android sênior, especialista em sistemas embarcados, Bluetooth BLE, segurança da informação e desenvolvimento full-stack.

## 2. Dispositivo prioritário

- Smartphone: POCO X8 Pro.
- Modelo: 2511FPC34G.
- Sistema: Android 16.
- HyperOS: 3.0.309.0.
- Bootloader bloqueado.
- Sem root inicialmente.
- Autorizo configurações e concessões de permissões compatíveis via ADB.
- O desenvolvimento deve priorizar esse dispositivo. Compatibilidade com outros aparelhos será considerada futuramente.

Não desbloquear o bootloader nem comprometer as proteções nativas do Android.

## 3. Arquitetura

O projeto deverá possuir quatro componentes:

1. Aplicativo Android nativo.
2. Firmware para ESP32-C3.
3. Painel web para controle remoto.
4. Ferramentas de instalação, configuração, diagnóstico e testes.

Tecnologias preferenciais:

- Android: Kotlin.
- Interface: Jetpack Compose.
- Comunicação: Bluetooth Low Energy (BLE).
- Firmware: C/C++ com PlatformIO.
- Banco local: Room.
- Armazenamento seguro: Android Keystore.
- Backend: solução econômica, segura e preferencialmente gratuita dentro dos limites de utilização pessoal.

Avalie as tecnologias antes de implementar e documente as decisões.

## 4. Hardware do chaveiro

Utilizar inicialmente um ESP32-C3 Super Mini.

O dispositivo final deverá possuir:

- Botão físico programável.
- LED indicador.
- Motor de vibração.
- Bateria recarregável.
- Circuito de carregamento e proteção adequado.
- Monitoramento de bateria.
- Caixinha compacta.
- Possibilidade de atualização do firmware.

Priorizar autonomia, tamanho reduzido e baixo custo.

Custo-alvo inicial: até R$ 70, sujeito à disponibilidade dos componentes.

Não presumir que a placa possui circuito de carregamento integrado.

Fornecer:

- Lista de componentes.
- Esquema elétrico.
- Pinagem.
- Instruções de montagem.
- Orientações sobre alimentação e proteção da bateria.
- Estimativa de autonomia.
- Sugestão de caixinha para impressão 3D.
- Arquivo STL ou modelo paramétrico, quando as dimensões finais estiverem definidas.

## 5. Comunicação Bluetooth

Implementar comunicação BLE autenticada entre o ESP32 e o Android.

Requisitos:

- Pareamento seguro.
- Identificação exclusiva do dispositivo autorizado.
- Proteção contra falsificação de comandos.
- Proteção contra repetição de mensagens.
- Confirmação de recebimento dos comandos.
- Reconexão automática.
- Monitoramento de conexão.
- Monitoramento de bateria.
- Heartbeat periódico.
- Consumo energético reduzido.

Avaliar CompanionDeviceManager, CompanionDeviceService e serviços em primeiro plano conforme as restrições do Android 16.

Não utilizar apenas o endereço MAC como mecanismo de autenticação.

## 6. Botão físico

Configuração inicial:

- Um clique: bloqueio imediato do celular.
- Dois cliques: SOS e compartilhamento de localização.
- Pressionamento por três segundos: modo ROUBADO.
- Outros gestos poderão ser adicionados futuramente.

Todos os gestos deverão ser configuráveis.

O ESP32 deverá confirmar por vibração ou LED se o comando foi recebido pelo smartphone.

Diferenciar confirmação real de simples tentativa de envio.

## 7. Detecção automática de furto

Cenário prioritário:

O usuário está em um trem lotado e alguém retira o celular do seu bolso sem que ele perceba.

O sistema deverá detectar:

- Perda de conexão BLE.
- Ausência de heartbeat.
- Afastamento provável.
- Queda persistente da intensidade do sinal, quando útil.

Não utilizar RSSI isoladamente como prova de furto.

Ao detectar afastamento:

1. O ESP32 deverá vibrar para alertar o proprietário.
2. O celular deverá bloquear a tela.
3. Registrar a última localização disponível.
4. Iniciar uma contagem regressiva configurável.
5. Permitir cancelamento autenticado.
6. Caso não seja cancelado, ativar o protocolo antifurto.
7. Enviar SMS aos contatos de confiança.
8. Iniciar rastreamento.
9. Ativar o modo escândalo conforme a configuração do usuário.

Tempo inicial sugerido: 30 segundos.

Implementar mecanismos contra falsos positivos, interferências, bateria descarregada e desconexões temporárias.

Permitir configurar perfis de sensibilidade.

## 8. Máquina de estados

Implementar uma máquina de estados explícita e persistente:

- DESARMADO.
- PROTEGIDO.
- AFASTAMENTO_SUSPEITO.
- CONTAGEM_REGRESSIVA.
- ROUBADO.
- SOS.
- VINGANCA.
- RECUPERADO.
- SIMULACAO.

Cada transição deverá possuir condições, autenticação, registro de eventos e regras de recuperação.

Evitar conflitos entre comandos simultâneos.

## 9. Modo ROUBADO

Protocolo antifurto principal.

Poderá ser acionado por:

- ESP32.
- SMS autenticado.
- Painel web.
- Detecção automática de afastamento.
- Aplicativo local.

Funcionalidades:

- Bloquear imediatamente a tela.
- Elevar o volume de mídia e alarme, quando permitido.
- Ativar sirene nativa do aplicativo.
- Piscar a lanterna.
- Reproduzir mensagem de voz.
- Registrar localização.
- Atualizar localização periodicamente.
- Enviar alertas aos contatos autorizados.
- Informar bateria e conectividade.
- Tentar manter a conectividade disponível.
- Restringir funções não essenciais quando suportado pelas APIs oficiais.
- Preservar registros relevantes para eventual boletim de ocorrência.

O modo deverá permanecer ativo até desativação autenticada, respeitando as limitações do sistema operacional.

Todas as ações automáticas deverão ser reversíveis.

## 10. Modo ESCANDALO

Implementar integralmente dentro do aplicativo, sem depender de aplicativos externos.

Recursos:

- Sirene de emergência incorporada ao APK.
- Volume máximo permitido.
- Lanterna intermitente.
- Mensagem falada.
- Repetição configurável.
- Funcionamento com tela bloqueada, quando permitido.
- Funcionamento sem internet.
- Desativação autenticada.

Mensagem padrão:

"ATENÇÃO! ESTE CELULAR FOI ROUBADO! ESTE APARELHO ESTÁ SENDO RASTREADO!"

Permitir personalização da mensagem.

Utilizar áudio local como alternativa ao Text-to-Speech caso este não esteja disponível.

Respeitar limites térmicos, consumo de bateria e restrições do Android.

Evitar frequências sonoras perigosas e efeitos luminosos excessivamente rápidos.

Permitir configurar acionamento automático ou manual, considerando situações de violência nas quais o alarme poderia aumentar o risco ao proprietário.

## 11. Modo SOS

Considerar o cenário em que o proprietário sofre uma agressão e fica inconsciente ou impossibilitado de pedir ajuda.

Após afastamento persistente e ausência de cancelamento:

- Enviar SMS automaticamente.
- Informar última localização conhecida.
- Informar horário da ocorrência.
- Informar nível de bateria.
- Iniciar rastreamento periódico.
- Informar aos contatos como controlar remotamente o aparelho.

O SMS deverá ser enviado pelo próprio smartphone, utilizando seu SIM.

Não depender de internet para essa função.

Modelo de mensagem:

🚨 ALERTA DE EMERGÊNCIA — SENTINELA

Meu celular detectou um possível furto. Posso estar impossibilitado de pedir ajuda.

Localização: [LINK GOOGLE MAPS]
Horário: [HORÁRIO]
Bateria: [BATERIA]

Você pode enviar comandos por SMS para meu número:

ESCANDALO — Ativa sirene, lanterna e aviso de roubo.

LOCALIZAR — Solicita localização atualizada.

BLOQUEAR — Bloqueia o aparelho.

SILENCIO — Desativa a sirene, mantendo a proteção.

Utilize a autenticação previamente cadastrada.

Caso suspeite de violência, acione a Polícia (190) ou o SAMU (192).

Não confronte possíveis criminosos.

Não incluir senhas permanentes na mensagem de emergência.

Implementar envio alternativo pela internet quando disponível.

Evitar spam e cobranças excessivas por SMS.

Não apresentar a detecção de afastamento como confirmação de agressão.

## 12. Comandos por SMS

Implementar comandos autenticados, com formato consistente e documentado.

Comandos iniciais:

| Comando | Função |
|---|---|
| ROUBADO | Ativa protocolo antifurto |
| ESCANDALO | Ativa sirene, voz e lanterna |
| LOCALIZAR | Retorna localização |
| BLOQUEAR | Bloqueia tela |
| STATUS | Retorna estado, bateria e conectividade |
| SILENCIO | Desativa alerta sonoro |
| SOS | Ativa protocolo de emergência |
| PARAR | Encerra protocolo autorizado |
| VINGANCA | Inicia protocolo mestre |

Requisitos:

- Lista de números autorizados.
- Permissões individuais por contato.
- Autenticação adicional.
- Limitação de tentativas.
- Proteção contra repetição.
- Registro de comandos.
- Confirmação de execução.
- Tratamento de comandos inválidos.
- Tratamento de ausência de sinal.
- Suporte a dual SIM, quando possível.

Não confiar exclusivamente no número do remetente.

Não enviar informações sensíveis a números não autorizados.

## 13. Modo VINGANCA — protocolo mestre

Este modo deverá ser separado do protocolo antifurto convencional.

Objetivo: maximizar a proteção dos dados e dificultar a reutilização indevida do dispositivo após confirmação definitiva do furto.

Cenário esperado:

O proprietário está em segurança, longe do criminoso, preferencialmente com boletim de ocorrência registrado.

Funcionalidades:

- Ativar integralmente o modo ROUBADO.
- Aplicar restrições adicionais suportadas oficialmente pelo Android.
- Preservar e exportar registros de ocorrência.
- Consolidar histórico de localização.
- Disponibilizar instruções para bloqueio do IMEI e SIM junto à operadora.
- Facilitar acesso às ferramentas oficiais de bloqueio e apagamento remoto do Google e Xiaomi.
- Orientar sobre consequências do apagamento, especialmente perda do rastreamento.

Requisitos obrigatórios:

- Exclusivo do proprietário.
- Autenticação reforçada.
- Confirmação em duas etapas.
- Nunca acionado automaticamente.
- Nunca acionado por perda de Bluetooth.
- Nunca acionado por simples clique físico.
- Registro de todas as ações.
- Nenhum dano físico ao dispositivo.
- Nenhuma manipulação perigosa de bateria.
- Nenhuma tentativa de corromper firmware ou partições.
- Nenhum apagamento automático de dados.

O apagamento definitivo deverá permanecer sob responsabilidade das ferramentas oficiais do fabricante e do Google.

## 14. Evidências

Implementar registro seguro de evidências relacionadas à ocorrência:

- Histórico de localização.
- Horários.
- Eventos de conexão e desconexão.
- Comandos recebidos.
- Estado da bateria.
- Estado de conectividade.
- Alertas enviados.
- Alterações detectáveis no estado do dispositivo.

Permitir exportação de relatório em PDF ou JSON.

Avaliar recursos de câmera, vídeo e áudio exclusivamente por APIs oficiais, mediante permissões, consentimento e indicadores de privacidade exigidos pelo Android.

Documentar as limitações de captura com tela bloqueada e aplicativo em segundo plano.

Não implementar gravação clandestina, ocultação de indicadores de privacidade ou mecanismos para contornar restrições de câmera e microfone.

## 15. Rastreamento

Implementar:

- Localização atual.
- Última localização conhecida.
- Precisão estimada.
- Horário da leitura.
- Histórico de deslocamento.
- Links do Google Maps.
- Armazenamento local temporário.
- Sincronização quando a internet retornar.
- Compartilhamento por SMS.
- Compartilhamento pelo painel web.

Permitir configurar frequência de atualização.

Equilibrar precisão, consumo de bateria e disponibilidade.

Nunca apresentar localização antiga como se fosse atual.

## 16. Permissões avançadas e ADB

Criar uma matriz real de capacidades do Android 16 e HyperOS 3.

Investigar e validar:

- Recebimento e envio de SMS.
- Localização em segundo plano.
- Bluetooth BLE.
- Notificações.
- Serviços em primeiro plano.
- Inicialização após reinicialização.
- Administração do dispositivo.
- Bloqueio de tela.
- Acesso à lanterna.
- Controle de volume.
- Política Não Perturbe.
- Otimização de bateria.
- Inicialização automática do HyperOS.
- Controle de Wi-Fi.
- Controle de dados móveis.
- Controle de localização.

Classificar cada recurso:

- Disponível normalmente.
- Disponível mediante autorização manual.
- Disponível mediante ADB.
- Dependente de privilégios de sistema.
- Indisponível.
- Ainda não validado.

Não presumir que ADB concede privilégios de root.

Criar scripts PowerShell para Windows:

- Verificar instalação do ADB.
- Detectar smartphone conectado.
- Verificar modelo e versão do Android.
- Instalar APK.
- Solicitar ou conceder permissões compatíveis.
- Verificar permissões.
- Executar diagnóstico.
- Exportar logs.
- Revogar configurações concedidas.

Documentar todos os comandos e consequências.

Não desativar SELinux, Verified Boot, Play Protect ou mecanismos essenciais de segurança.

## 17. Proteções nativas

Integrar conceitualmente o SENTINELA às proteções oficiais disponíveis:

- Factory Reset Protection (FRP).
- Localizador do Google.
- Bloqueio remoto do Google.
- Proteção contra roubo do Android.
- Bloqueio por detecção de furto.
- Bloqueio de dispositivo offline.
- Proteções Xiaomi, quando disponíveis.

Criar checklist para configuração e verificação manual.

Não tentar contornar FRP.

Não prometer que o SENTINELA sobreviverá à formatação.

## 18. Painel web

Criar painel responsivo, acessível pelo navegador de qualquer dispositivo.

Cenário:

O proprietário perdeu o celular e precisa utilizar o computador de outra pessoa para acessar o SENTINELA.

Funcionalidades:

- Autenticação segura.
- Códigos de recuperação independentes do smartphone roubado.
- Última localização.
- Mapa.
- Histórico.
- Nível de bateria.
- Última comunicação.
- Estado do protocolo antifurto.
- Envio de comandos.
- Confirmação de execução.
- Gerenciamento de contatos.
- Exportação de relatório.
- Protocolo VINGANCA.

Diferenciar claramente:

- Comando enviado.
- Comando pendente.
- Comando recebido.
- Comando executado.
- Comando expirado.
- Falha de execução.

Não indicar sucesso antes da confirmação do dispositivo.

Utilizar HTTPS e autenticação robusta.

Implementar expiração de comandos pendentes para evitar execuções inesperadas muito tempo depois.

Não exigir abertura de portas no smartphone.

Não depender de endereço IP fixo.

Priorizar infraestrutura gratuita ou de baixo custo.

Documentar eventuais limites e custos recorrentes.

## 19. Interface Android

Interface moderna, em português brasileiro, com tema escuro.

Tela inicial:

- Estado da proteção.
- Estado do ESP32.
- Bateria do ESP32.
- Bateria do smartphone.
- Permissões disponíveis.
- Último teste.
- Estado da conectividade.
- Botão armar/desarmar.
- Botão testar proteção.

Outras telas:

- Configuração do ESP32.
- Contatos de confiança.
- Comandos SMS.
- Configuração de sirene.
- Detecção de afastamento.
- Configuração SOS.
- Histórico.
- Diagnóstico.
- Permissões.
- Segurança.
- Simulação.
- Configurações avançadas.

O aplicativo deverá permanecer visível e identificável no sistema.

## 20. Segurança

Considerar o aplicativo como uma ferramenta sensível.

Implementar:

- Android Keystore.
- Armazenamento seguro de credenciais.
- Autenticação local por biometria ou credencial do dispositivo.
- Autenticação dos comandos remotos.
- Controle de acesso por função.
- Proteção contra replay.
- Rate limiting.
- Validação de entradas.
- Comunicação criptografada.
- Logs sem exposição de segredos.
- Revogação de contatos e acessórios.
- Recuperação segura da conta.
- Confirmação reforçada para operações críticas.

Não armazenar senhas em texto puro.

Não incluir credenciais fixas no código.

Não implementar mecanismos ocultos de persistência ou evasão das proteções do Android.

## 21. Funcionamento em segundo plano

Este é um requisito crítico.

Testar o comportamento com:

- Tela apagada.
- Tela bloqueada.
- Aplicativo minimizado.
- Aplicativo removido dos recentes.
- Economia de bateria.
- Doze Mode.
- Reinicialização.
- Bluetooth desconectado.
- Wi-Fi desconectado.
- Dados móveis desativados.
- SIM removido.
- Ausência de internet.
- Bateria baixa.
- Aplicativo encerrado pelo sistema.

Diferenciar encerramento pelo sistema de parada forçada pelo usuário.

Não prometer funcionamento após force-stop quando o Android impedir a execução.

Documentar limitações antes e depois do primeiro desbloqueio após reinicialização.

## 22. Modo simulação

Criar ambiente seguro para testes.

O modo simulação deverá permitir:

- Simular afastamento.
- Simular furto.
- Simular SOS.
- Simular comandos SMS.
- Simular perda de internet.
- Simular perda de Bluetooth.
- Simular bateria baixa.
- Simular protocolo VINGANCA.
- Visualizar ações que seriam executadas.
- Testar sirene por duração limitada.
- Testar envio para contato previamente autorizado.

Nenhuma operação irreversível poderá ser executada nesse modo.

## 23. Testes obrigatórios

Criar testes unitários, de integração e testes manuais.

Cenários mínimos:

1. Furto em trem lotado.
2. Celular esquecido em casa.
3. Desconexão temporária.
4. ESP32 descarregado.
5. Proprietário inconsciente.
6. SMS autorizado.
7. SMS não autorizado.
8. Tentativa de falsificação de comando.
9. Repetição de comando antigo.
10. Celular sem internet.
11. Celular sem SIM.
12. Celular reiniciado.
13. Celular com tela bloqueada.
14. Economia de bateria ativa.
15. Alarme disparado acidentalmente.
16. Recuperação do aparelho.
17. Comandos simultâneos.
18. Falha do backend.
19. Comando remoto expirado.
20. Tentativa indevida de ativar VINGANCA.

Criar relatório indicando:

- Testado.
- Aprovado.
- Reprovado.
- Não testado.
- Bloqueado pelo sistema.
- Necessita validação física.

Não declarar testes físicos como realizados sem acesso real ao dispositivo.

## 24. Estrutura do repositório

Organizar aproximadamente desta maneira:

SENTINELA/
- android/
- firmware/
- backend/
- web/
- hardware/
- scripts/
- tests/
- docs/
- releases/
- README.md
- CHANGELOG.md
- SECURITY.md
- AGENTS.md
- .gitignore

Criar documentação suficiente para que outro desenvolvedor consiga continuar o projeto.

## 25. Entregáveis

- Código-fonte Android completo.
- APK de desenvolvimento.
- APK release assinado para instalação pessoal.
- Firmware ESP32.
- Binário compilado do firmware.
- Painel web funcional.
- Backend configurável.
- Scripts PowerShell.
- Scripts ADB.
- Documentação de instalação.
- Manual do usuário.
- Manual de montagem do ESP32.
- Lista de componentes.
- Matriz de permissões.
- Relatório de testes.
- Modelo de ameaças.
- Documentação de segurança.
- Histórico de alterações.
- Roadmap de melhorias.

Não incluir chaves privadas de assinatura no repositório.

## 26. Etapas de desenvolvimento

FASE 0 — Viabilidade

Pesquisar documentação oficial atualizada, identificar restrições reais do Android 16 e definir arquitetura.

FASE 1 — Aplicativo básico

Implementar bloqueio, sirene, lanterna, voz, localização e interface inicial.

FASE 2 — SMS

Implementar autenticação, comandos, contatos de confiança e alertas SOS.

FASE 3 — ESP32

Implementar firmware, comunicação BLE, botão, heartbeat e detecção de afastamento.

FASE 4 — Integração

Integrar aplicativo e hardware, validar reconexão e funcionamento em segundo plano.

FASE 5 — Controle remoto

Implementar backend, painel web, autenticação e comandos remotos.

FASE 6 — Segurança

Implementar protocolo mestre, registros, proteções adicionais e revisão de segurança.

FASE 7 — Hardware definitivo

Definir bateria, autonomia, vibração, carregamento e caixinha.

FASE 8 — Validação

Executar testes disponíveis, corrigir problemas e preparar instalação definitiva.

## 27. Instruções de trabalho para o Codex

- Trabalhe autonomamente sempre que possível.
- Não pare após criar apenas um plano.
- Crie os arquivos e implemente as funcionalidades.
- Compile cada componente conforme avança.
- Execute os testes disponíveis.
- Corrija erros encontrados.
- Utilize Git e commits organizados.
- Consulte documentação oficial atualizada.
- Não invente APIs ou permissões.
- Não utilize funções fictícias como se fossem funcionais.
- Identifique claramente funcionalidades experimentais.
- Não esconda limitações técnicas.
- Não declare uma funcionalidade concluída sem implementação e validação correspondente.
- Não execute alterações irreversíveis no smartphone.
- Solicite minha intervenção apenas quando precisar de acesso físico, autorização, credenciais, aquisição de componentes ou decisão importante.
- Registre decisões técnicas em docs/DECISIONS.md.
- Mantenha docs/PROGRESS.md atualizado para permitir continuidade em futuras sessões.
- Preserve todas as especificações deste documento no repositório.

Comece agora inspecionando o ambiente de desenvolvimento, verificando ferramentas instaladas, criando a estrutura do projeto e executando a FASE 0.

Em seguida, avance para a implementação funcional.

O objetivo final é entregar um sistema antifurto pessoal, seguro, econômico, confiável, modular e expansível.

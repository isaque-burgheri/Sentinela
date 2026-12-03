# Segurança do SENTINELA

Uso pessoal e identificável, somente no aparelho do proprietário. O projeto não oferece garantia de prevenção/recuperação de furto nem de disponibilidade em caso de violência. Afastamento não comprova agressão. O alarme automático deve ser opt-in, pois pode aumentar o risco em certas situações.

Não incluir senhas, chaves de BLE/SMS, tokens, localização pessoal ou chaves de assinatura em commits/issues. Dados locais, exportações e backups do backend exigem proteção do sistema operacional e armazenamento criptografado quando disponível. Relatórios JSON não constituem prova pericial inviolável.

Chaves de assinatura ficam fora do repositório, com cópia de segurança offline. Android Keystore protege chaves em repouso e pode perder acesso após reset ou mudança de credenciais conforme a chave; não impede uso indevido dentro de processo comprometido. Perda da chave de assinatura pode impedir atualização sobre instalação existente.

Backend deve ficar em loopback por padrão. Para acesso externo, use HTTPS, proxy confiável e autenticação; nunca exponha servidor HTTP simples diretamente à internet. Preserve códigos de recuperação em local independente do telefone. Revogue o token do dispositivo e as sessões se houver comprometimento.

BLE e SMS necessitam segredo por acessório/contato, autenticação de cada mensagem, contexto de sessão/contador, controle de tentativas e revogação. Pareamento, MAC ou número telefônico isoladamente não autorizam comandos. Não use o mesmo segredo em canais diferentes. SMS não oferece confidencialidade de conteúdo: limite dados e destinatários. Autorize SMS de teste separadamente e considere cobranças.

VINGANCA só pode ser solicitado pelo proprietário com autenticação reforçada e confirmação em duas etapas. Não executa wipe, dano, corrupção, modificação de firmware/partições ou alterações perigosas de energia. Apagamento definitivo pertence às ferramentas oficiais; após apagamento, o rastreamento do SENTINELA deixa de funcionar.

Respeitar as permissões/indicadores Android. Não implementar captura clandestina, ocultação do app, evasão de force-stop, desbloqueio do bootloader, contorno de FRP ou desativação de SELinux/Verified Boot/Play Protect. Não utilizar acessibilidade como atalho para superar restrições de sistema.

Suspeita de falha: interrompa exposição pública do backend, preserve registro mínimo sem segredos e revise `docs/THREAT_MODEL.md`. Ainda não existe canal público dedicado a vulnerabilidades; comunicar ao mantenedor de forma privada, sem divulgar credenciais em relatório aberto.

## Correção solicitada pelo proprietário — SMS simples

Decisão explícita: contatos cadastrados enviam somente STATUS, LOCALIZAR, BLOQUEAR, ESCANDALO, SILENCIO, ROUBADO ou SOS. Sem script, chave ou contador no uso comum, inclusive contatos existentes. Permissões individuais e limites permanecem. Maiúsculas/minúsculas, acentos e espaços externos são normalizados; números brasileiros são comparados integralmente com DDD. VINGANCA e PARAR não são aceitos em SMS simples. S1 assinado permanece como opção avançada. O proprietário priorizou usabilidade emergencial: SMS simples confia no número e perde autenticação criptográfica e proteção contra replay do protocolo S1; falsificação de remetente, SIM swap e comandos atrasados são limitações reais. Esta decisão substitui as instruções anteriores que exigiam assinatura para todos os SMS. Nenhum envio real de teste foi feito pelo agente.

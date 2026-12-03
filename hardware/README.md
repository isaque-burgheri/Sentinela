# Chaveiro ESP32-C3 — projeto elétrico preliminar

**Não montado nem medido.** Placas Super Mini variam. Antes de comprar/ligar conferir
dimensões, regulador, proteção USB, pinagem e memória da unidade real. A placa não
é considerada carregador nem proteção de bateria. Custo-alvo R$70 permanece **não
validado por cotação**; não comprometer proteção para caber no orçamento.

## BOM e orçamento de planejamento (não são preços de mercado)

| Item | Quantidade | Teto alocado sugerido |
|---|---:|---:|
| ESP32-C3 Super Mini USB-C 4 MB | 1 | R$20 |
| LiPo 1S protegida, 3,7 V nominal / 4,2 V carga, 300–500 mAh, origem confiável | 1 | R$18 |
| Módulo carregador 1S TP4056 **com proteção**, corrente ajustada a 100 mA | 1 | R$6 |
| Conversor boost 5 V, ≥300 mA, medir consumo ocioso | 1 | R$5 |
| Motor moeda nominal 3 V, corrente confirmada no datasheet | 1 | R$4 |
| MOSFET canal N lógico qualificado a VGS 2,5/3,3 V, diodo flyback, resistores, LED, botão, capacitores | conjunto | R$6 |
| Chave liga/desliga, seletor/jumper alimentação, fios, conector polarizado, caixinha | conjunto | R$11 |
| Total planejado, sem frete/ferramentas/impressão | | R$70 |

Referências de componentes para selecionar/dimensionar: MOSFET AO3400A genuíno
(conferir RDS(on) a 2,5 V e corrente do motor), diodo Schottky SS14, LED vermelho
2 mA, resistores 100 Ω/1 kΩ/100 kΩ 1%, capacitores 100 nF cerâmico e 100 µF de
tensão nominal ≥6,3 V. São referências de engenharia, não fornecedores aprovados;
validar datasheets e pinagem dos encapsulamentos recebidos antes de soldar.

Alocação não garante disponibilidade, qualidade ou preço. Se não houver módulo com
carga segura para a célula, rever o orçamento. Motor 3 V não pode receber diretamente
4,2 V do pack. Buck/boost 3,3 V eficiente + power-path BQ24074 é alternativa final
melhor para autonomia/uso durante carga, com custo e layout ainda a avaliar. Usar
módulos com esquema e fabricante identificáveis; circuito abaixo não é PCB final.

## Esquema funcional para protótipo de baixo custo

```text
USB 5 V dedicado -> TP4056 IN+ / IN-
LiPo 1S protegida -> TP4056 B+ / B- (conferir polaridade!)
TP4056 OUT+ -> chave S1 -> BOOST IN+
TP4056 OUT- ----------------> BOOST IN- e GND comum
BOOST OUT+ ajustado e medido 5,0 V -> seletor J1 EXT -> pino 5V ESP
BOOST OUT- -------------------------------------> GND ESP
USB do ESP -> alimentação USB da placa somente com J1 EXT desconectado

ESP 3V3 -> motor 3 V (+) [somente se motor permitir 3,3 V; confirmar corrente/regulador]
motor (-) -> drain MOSFET N; source -> GND
GPIO6 -> 100R -> gate; gate -> 100k -> GND
diodo paralelo motor: catodo no (+), anodo no drain
capacitor desacoplamento 100nF + 100uF junto ao motor/3V3

GPIO4 -> botão momentâneo -> GND (pullup interno)
GPIO5 -> 1k -> LED externo anodo; catodo -> GND
PACK OUT+ após S1 -> 100k -> ADC GPIO0 -> 100k -> GND
ADC GPIO0 -> 100nF -> GND
```

Carregar com S1 **desligada**: TP4056 simples não oferece power-path. A carga do
ESP/motor em paralelo pode impedir terminação correta. Reajustar RPROG de acordo
com o datasheet do módulo/CI para 100 mA (TP4056 genuíno tipicamente 12 kΩ; confirmar
na documentação da peça). Módulo padrão 1 A não serve automaticamente para célula
pequena. Corrente máxima é a especificada pelo fabricante da célula; 100 mA só é
adequado se permitido pela célula. Não usar pack inchado/danificado nem carregar
sem supervisão. Preferir pack com NTC e carregador que monitore temperatura na versão
definitiva; sem isso o protótipo não é produto certificado para carregar no bolso.

J1 deve impedir fisicamente alimentação USB do ESP e boost ao mesmo tempo. Não
presumir isolamento de VBUS na Super Mini. Para programação: S1 OFF e J1 EXT aberto,
somente USB no ESP; desconectar USB antes de reativar EXT. Nunca conectar LiPo direto
ao pino 3V3 ou GPIO. Não alimentar 5V com 4,2V esperando regulação garantida.

Proteção 1S precisa sobrecarga, descarga profunda, curto e sobrecorrente compatíveis.
Não substituir proteção por software. Conectores JST de fornecedores diferentes
podem inverter polaridade. Verificar com multímetro. Antes da bateria usar fonte
limitada em corrente e inspecionar curtos; medir 5 V e 3,3 V sob pulso do motor.
Se regulador da placa não suportar ESP + motor com margem, usar regulador separado
3 V para o motor e manter driver MOSFET; não exigir corrente pelo GPIO.

## Pinagem firmware

| Sinal | GPIO | Ligação |
|---|---:|---|
| Botão usuário | 4 | Contato para GND, pullup interno, debounce 30 ms |
| LED externo | 5 | Resistor série 1 kΩ, ativo HIGH |
| Vibração | 6 | Apenas gate do driver; resistor 100 Ω e pulldown 100 kΩ |
| Bateria | 0 (ADC) | Divisor 100k/100k + 100nF; máximo esperado 2,1 V |

Ligar o topo do divisor **após S1**, antes do boost, para não injetar corrente no
GPIO com ESP desligado. Durante programação USB com S1 OFF a leitura da bateria
não é válida. Não inferir bateria vazia a partir dessa condição de bancada.

Evitar GPIO2/8/9 como sinais externos que alterem boot: são strapping pins. GPIO18/19
são USB no C3, preservar. LED integrado pode estar em GPIO8 e ser ativo LOW; firmware
usa LED externo GPIO5 para não depender dessa variação. Os nomes GPIO são os do chip,
não numeração de posição física do conector. Confirmar serigrafia na placa real.

## Bateria, calibração e autonomia

Firmware calcula `Vpack = ADC_mV * 2` com divisor ideal 1:1, e envia tensão, não
porcentagem. Sem divisor a leitura pode flutuar; não usar telemetria até montagem.
Calibrar contra multímetro em pelo menos 3,3 / 3,7 / 4,2 V e registrar correção.
Tensão sob carga/temperatura não é indicador linear de capacidade. Queda do ESP por
subtensão parece desconexão; Android deve levar em conta a última bateria conhecida
sem assumir que toda perda é furto. Não há detecção hardware de pack desconectado.

Estimativa **não medida** para 400 mAh e 80% de capacidade útil: se corrente média
equivalente no pack for 10 mA, 32 h; 20 mA, 16 h; 40 mA, 8 h. Fórmula
`horas ≈ capacidade_mAh × 0,8 / corrente_média_pack_mA`. Não são promessas de autonomia.
Boost, LED de energia, regulador da Super Mini e firmware sem modem sleep podem
dominar consumo. Medir no pack, incluindo publicidade, conexão, vibração e USB
desconectado. Se medir na saída 5 V, converter potência e eficiência para corrente
no pack. Não remover LED/regulador sem revisão elétrica. Carga 100 mA em 400 mAh
pode levar mais de 4 h por fase CV e perdas; medir e respeitar datasheet da célula.

## Caixa e montagem mecânica

`enclosure.scad` é modelo paramétrico de **envelope**, sem medidas assumidas de placa
ou célula. Não gerar STL definitivo antes de medir placa, USB, botão, carregador,
bateria, folga de fios e motor reais. Imprimir primeiro gabarito sem bateria, verificar
acesso aos conectores e ausência de pressão/perfuração na LiPo. Preferir separador
isolante, bordas arredondadas e parafusos fora da região da célula. Não colocar metal
junto à antena; validar alcance com caixa e corpo do usuário. Não deixar célula solta
nem colar sobre seus terminais. Modelo não valida resistência estrutural do olhal.

## Fontes oficiais consultadas

- [Espressif schematic checklist](https://docs.espressif.com/projects/esp-hardware-design-guidelines/en/latest/esp32c3/schematic-checklist.html): strapping e limites GPIO.
- [BQ24074 power-path](https://www.ti.com/lit/ds/symlink/bq24074.pdf): opção para alimentação e carga simultâneas; não integrada no protótipo TP4056.
- [TPS63031 buck-boost](https://www.ti.com/lit/ds/symlink/tps63031.pdf): alternativa 3,3 V eficiente; exige projeto/regulação e isolamento USB compatíveis.

Conclusões para a Super Mini e custo são decisões de engenharia preliminares,
dependentes da revisão adquirida; não atribuídas a um esquema oficial dessa placa.

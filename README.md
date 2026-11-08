# Ponto Verde

Avaliador local de ofertas de corrida para Android. Lê a oferta que aparece na tela
dos apps de motorista, calcula R$/km e R$/h, pinta um cartão com a cor da oferta e
guarda tudo num histórico local, dia a dia.

**Pacote:** `com.pontoverde.app` · **Versão:** 0.2.4 · **Uso:** estritamente pessoal.

## Privacidade

O APK **só usa a internet quando o corretor IA está ligado** (Ajustes → Avançado →
Opções de desenvolvedor). Com o corretor desligado — que é o padrão — nenhuma
requisição é feita: o serviço nem tenta abrir conexão sem uma API key configurada.
A imagem capturada é reciclada após o reconhecimento; o texto só é guardado se você
ligar "Guardar texto lido", e o log de treino só grava se você ligar "Registrar cada
leitura".

## Requisitos para compilar

| item | valor usado |
|---|---|
| JDK | 25 (o JBR do Android Studio serve) |
| Gradle | 9.6.0 |
| AGP | 9.4.0 (Kotlin embutido) |
| Android SDK | platform 37, build-tools 36.0.0 |
| Dispositivo | Android 11+ (API 30), por causa de `takeScreenshot` |

O projeto foi compilado com `compileSdk 37`, `targetSdk 36`, `minSdk 30`.

## Compilar

```powershell
# na raiz do projeto (ponto-verde/)

# primeira vez (precisa de internet para baixar Compose, ML Kit e dependências)
.\gradlew.bat :app:assembleDebug

# depois, offline
.\gradlew.bat :app:assembleDebug --offline

# testes do núcleo (JVM, sem aparelho)
.\gradlew.bat :app:testDebugUnitTest
```

APK gerado em `app/build/outputs/apk/debug/app-debug.apk` (~77 MB, por causa do modelo
de OCR embutido).

## Instalar

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.pontoverde.app/.MainActivity
```

## Configurar no celular

1. **Acessibilidade:** aba Copiloto → "Ativar copiloto" (o app oferece o atalho
   "Abrir acessibilidade") → Ponto Verde → ativar.
2. **Sobrepor:** Início → "Sobrepor" → permitir desenhar sobre outros apps.
3. Abra o Uber ou o 99 e espere uma oferta. O cartão aparece sobre a tela e a oferta
   entra no histórico do dia.

Sem oferta por perto? Início → **Calcular oferta** digita os números e mostra a mesma
avaliação, e o botão "Ver no cartão" desenha o cartão flutuante.

### Testar com um print

O leitor só observa o Uber e o 99. Para testar com um print aberto na galeria ou no
WhatsApp, ligue **Ajustes → Avançado → Opções de desenvolvedor → Ler qualquer app**.
Nesse modo o app lê a janela que está na frente (nunca a própria tela). Desligue depois
do teste.

### Print da oferta

Ligue **Ajustes → Dados → Salvar print das ofertas**. A imagem da oferta passa a ser
guardada junto do registro no histórico (armazenamento interno do app). No detalhe da
oferta, o botão **Baixar em Downloads** copia a imagem para
`Download/Ponto Verde/`, sem pedir permissão de armazenamento.

### Bolha flutuante

Enquanto o copiloto está ligado, uma bolha **PV** fica sobre os outros apps, com a
**temperatura do aparelho** logo abaixo. Tocar força uma leitura da tela; arrastar muda a
posição (ela é lembrada). Dentro do app a bolha some — e com o copiloto desligado ela não
aparece em lugar nenhum.

A temperatura vem da **bateria** — a única que o Android entrega para apps comuns; a do
processador exige permissão de sistema. É atualizada a cada 30 s, fica âmbar acima de
40 °C e vermelha acima de 44 °C. Com o Uber aberto no monitor do Smart Connect o celular
fica na mão: a bolha é o termômetro de bolso para ver se ele está esquentando.

### Log de treino

Ajustes → Avançado → Opções de desenvolvedor → **Log de treino → Registrar cada
leitura**. Com isso, cada leitura (automática ou forçada) grava em
`files/log_treino/` um par de arquivos:

- `oferta_<data>_<pacote>.jpg` — a imagem recortada que o OCR enxergou;
- `oferta_<data>_<pacote>.json` — texto bruto do ML Kit, o que o parser entendeu,
  a avaliação final e, quando houver, a resposta da IA.

É o material para calibrar as heurísticas do parser: quando uma oferta é lida errado,
o JSON mostra exatamente o que a tela dizia e o que o OCR devolveu. O botão **Exportar
ZIP para Downloads** junta tudo em `Download/Ponto Verde/` e o **Compartilhar ZIP**
manda por WhatsApp, Drive ou e-mail. Para puxar no PC:

```powershell
adb pull "/sdcard/Download/Ponto Verde"
```

O log é diagnóstico e nunca derruba a leitura: se a gravação falhar, o cartão aparece
do mesmo jeito.

O cartão tem um botão **⚠ leitura errada**: ele marca o evento daquele momento
(`leitura_errada: true` + `marcada_em` no JSON) e anota o arquivo em
`log_treino/marcadas.txt`. Serve para separar, na hora, as leituras que você
percebeu que estavam erradas — o motivo exato fica guardado junto com o OCR e a
imagem daquela oferta. As Opções de desenvolvedor mostram quantas foram marcadas.

### Corretor IA (opcional, NVIDIA Nemotron)

Ainda em Opções de desenvolvedor, o cartão **Corretor IA (NVIDIA Nemotron)** liga um
segundo leitor: quando o parser local não entende a oferta (ou em toda leitura, se
"IA em todas as leituras" estiver ligado), o texto bruto do OCR é enviado para a API
da NVIDIA e a resposta em JSON é usada no lugar. A chave é sua, fica salva nas
preferências do app e o endpoint/modelo são configuráveis — o padrão é
`https://integrate.api.nvidia.com/v1/chat/completions` com
`nvidia/nemotron-3.5-bolt-e4b`.

Esse modelo foi escolhido por benchmark, não por tamanho: em 11 cartões (Uber, 99,
OCR com `lhe55 min`, valor com milhar, `Est. de R$/km`, surge, texto com lixo e
conversa que não é oferta) o **bolt** acertou todos em 0,45–2,0 s. O
`nemotron-3-super-120b-a12b` devolve 404 nessa conta, o `ultra-550b` e o
`lightning-30b` devolvem conteúdo vazio com `max_tokens=300`, e
`deepseek-v4.1-flash`, `gpt-oss-20b` e `glm-5.3-flash` estouram 60 s. Se quiser
testar outro, é só trocar o campo **Modelo** — o botão **Listar modelos da conta**
mostra os IDs válidos.

O cartão tem **Testar conexão** (manda uma oferta de exemplo) e **Listar modelos da
conta** (mostra os IDs que a sua chave pode usar). O resultado da IA aparece no log de
treino em `fonte: "ia"` e em `ia_bruta`.

## Estrutura

```
app/src/main/java/com/pontoverde/app/
  core/        modelo, avaliador, alertas, parser, formatação — Kotlin puro, testável na JVM
  data/        SQLiteOpenHelper (histórico) + SharedPreferences (ajustes) + repositório
  capture/     serviço de acessibilidade, cartão flutuante (Views), bolha, prints, TTS, Shizuku
  ui/          Compose: tema, componentes, quatro abas, calculadora
app/src/test/  62 testes: bordas, alertas, parser, custos, meta do dia, vigia, resposta da IA e ofertas reais
```

### Organização das telas

| aba | conteúdo |
|---|---|
| **Início** | "Meu dia": saldo líquido, bruto/despesas, ganho por km e hora, meta com custo, faturamento por app, gastos, km e horas — e **Dias salvos** |
| **Copiloto** | botão **Ativar/Desativar copiloto**, botão **Tela preta OLED** com a engrenagem de status, status do serviço, última leitura, **vigia (notificação)**, resumo de hoje e última oferta |
| **Histórico** | ofertas **por dia**, com seletor de data, resumo do dia e "Limpar histórico" |
| **Ajustes** | cartões recolhíveis: Aparência, Regras, Custos, Cartão, Alertas, Dados e Avançado |

Em **Ajustes → Avançado → Opções de desenvolvedor** ficam: permissões, modo rápido,
ler qualquer app, avisar falha, guardar texto, **log de treino**, **corretor IA
(NVIDIA Nemotron)**, calcular oferta, apagar histórico, estatísticas, **Shizuku
(experimental)** e **Recusa automática (experimental)**.

O cartão **Shizuku (experimental)** pede a permissão ao Shizuku e oferece **Religar
acessibilidade**: usa o shell do Shizuku para reativar o serviço do Ponto Verde sem
passar pelas configurações do sistema. É opcional — sem o Shizuku instalado ou
rodando, o app continua lendo normalmente e a acessibilidade volta pelas
configurações. (O Shizuku precisa estar em execução; não aperte "Começar" de novo se
ele já mostrar "em execução".)

## Meu dia, meta e dias salvos

A aba **Início** fecha o dia: saldo líquido (bruto − despesas), ganho por km e por
hora, faturamento por app, gastos, km rodados e horas trabalhadas. Abaixo do saldo
líquido aparecem, separadas, as reservas do dia: **combustível** (custo por litro ÷
consumo × km) e **manutenção** (reserva por km × km), para você saber quanto do
líquido já está comprometido com o carro.

A **meta de lucro** considera o custo do veículo. O que falta é convertido em km a
rodar pela margem real:

```
margem por km  = média de R$/km do dia − custo por km
km a rodar     = falta de líquido ÷ margem por km
falta de bruto = falta de líquido + custo por km × km a rodar
alvo de bruto  = bruto do dia + falta de bruto
```

Por isso o app mostra os três números juntos: quanto falta de **líquido**, quanto falta
de **faturamento** (que é maior que o buraco líquido, porque os km novos também
custam) e **quantos km** isso representa. Se a margem for zero ou negativa, o app avisa
em vez de dividir por zero.

**Salvar dia** guarda o fechamento do dia numa lista no fim da página. Um dia salvo pode
ser aberto (volta para aquela data, com o botão "hoje" no topo), editado e removido da
lista. **Zerar dia** limpa os lançamentos daquele dia, com confirmação.

**Saldo líquido como copinho de progresso:** o card do saldo líquido no topo da página
mostra um "copinho" que enche de baixo para cima conforme você bate a meta de lucro do
dia. No tema escuro o copinho começa preto e vai ficando verde (metade verde/metade
preto a 50%, todo verde quando bate a meta); no tema claro começa branco e fica todo
verde quando a meta é atingida. A cor vai do vermelho (longe da meta) ao amarelo e ao
verde, e quando a meta é batida o card fica com destaque verde nos dois temas.

## Custos e lucro

Ajustes → **Custos**: preço do litro, consumo (km/L), reserva de manutenção por km,
outros gastos e meta diária. Há um botão de valores típicos. Com isso o app calcula
`custo por km` e o cartão pode mostrar o **lucro**: valor − custo × km total. Ligue em
Ajustes → **Cartão → Lucro no cartão** (ou em Informações no cartão).

### Informações e tamanho do cartão

Ajustes → **Cartão → Informações no cartão** liga/desliga cada linha (R$/km, R$/h,
R$/min, só trecho, embarque, nota, lucro, tempo). O valor e a cor final aparecem
sempre. O **tamanho** (pequeno/médio/grande/extra grande), a posição e a opacidade
ficam no mesmo cartão de Ajustes.

### Modo tablet / segunda tela

Ligue em Ajustes → Cartão → **Modo tablet / segunda tela**. Nesse modo o app cria um
cartão **dentro da janela de cada app** (Uber e 99 ao mesmo tempo), respeitando a
posição escolhida, e usa o display da janela — inclusive tela externa (DeX/Smart
View). Desligado, volta ao cartão único no topo.

## Regras, alertas e aparência

Há **uma regra só**, que vale para Uber e 99: par ruim/bom de R$/km, de R$/h e de nota,
com passos finos. O embarque não tem cor própria — ele entra nos denominadores de
R$/km e R$/h — e o limite de embarque é um **alerta** em Ajustes → Alertas.

Cada alerta tem seu próprio interruptor (valor mínimo, embarque km/min, trecho, viagem,
paradas, passageiro novo). Desligar um alerta não muda a cor.

Ajustes → **Aparência**: **Claro**, **Escuro** ou **Sistema**. O tema escuro é feito
para OLED — fundo e cartões em preto puro, contornos verdes discretos e acentos neon
(verde, âmbar e vermelho) para as cores da oferta.

## Telas

Capturas reais no Motorola Edge 20 Pro, com o tema escuro, em `docs/telas/`:

| arquivo | tela |
|---|---|
| `tela-inicio.png` | Meu dia com saldo, meta e custo por km |
| `tela-dia.png` | Meu dia rolado: faturamento por app, gastos, km, horas e Dias salvos |
| `tela-historico.png` | histórico do dia com resumo e "Limpar histórico" |
| `tela-seletor-dia.png` | seletor de data (dias futuros desabilitados) |
| `tela-copiloto.png` | Copiloto: botão de ligar/desligar, tela preta OLED e o que ele já viu |
| `tela-preta-oled.png` | Tela preta OLED ativada com X de saída no canto direito |
| `tela-ajustes.png` | Ajustes em cartões recolhíveis |
| `tela-detalhe.png` | detalhe com as cores por critério |
| `tela-cartao.png` | cartão flutuante sobre a tela |
| `tela-cartao-print.png` | cartão lendo um print aberto na galeria (modo de teste) |
| `tela-cartao-centro.png` | cartão no topo central (posição configurável) |
| `tela-cartao-lucro.png` | cartão com lucro real (R$ 14 − custo de 7 km) |
| `tela-custos.png` | custos do veículo e custo por km |
| `tela-dev.png` | Opções de desenvolvedor |
| `tela-calculadora.png` | calculadora manual |

As capturas de cartão e de custos são do Galaxy S20 FE, no tema claro, e continuam
válidas para aquelas telas.

## O que já funciona

- Avaliação com as bordas corretas (`>=` nos limites bons, `>` nos ruins).
- **Embarque entra no cálculo**: R$/km e R$/h usam trecho + embarque (km e minutos).
- Histórico em SQLite **por dia**, com seletor de data, cores por critério e decisão
  aceitei/recusei.
- **Uma regra global** para Uber e 99, editável em passos finos.
- **Meu dia** com saldo, bruto/despesas, ganho por km/hora, faturamento por app, gastos,
  km, horas e **meta que desconta o custo por km**.
- **Salvar dia / dias salvos**, com abrir, editar e remover.
- Cartão flutuante arrastável, com opacidade, posição, tamanho e tempo configuráveis.
- Narração da cor final (TTS do sistema).
- Cada alerta com seu próprio interruptor (valor, embarque, trecho, viagem, paradas,
  passageiro novo); embarque bloqueado cala os alertas numéricos.
- **Custos do veículo** com padrão (etanol 4,19/L, 9 km/L, 0,25/km, meta 300) e **lucro
  real no cartão**, opcional.
- **Modo tablet / segunda tela**: um cartão dentro da janela de cada app, inclusive em
  tela externa (DeX/Smart View), e a bolha em todas as telas.
- Print da oferta no histórico, com download para `Download/Ponto Verde/`.
- Modo de teste para ler qualquer app (inclusive um print aberto na galeria).
- **Tema claro, escuro (OLED) ou o do sistema**, com cartões recolhíveis em Ajustes.
- Calculadora manual.
- **Saldo líquido como copinho de progresso** da meta de lucro do dia (verde quando bate).
- **Tela preta OLED** no Copiloto: cobre de preto a **tela do celular inteira**, e não a tela em que o app está desenhado — com o app aberto no monitor do Smart Connect o celular fica preto e o monitor continua normal. Fica ligada entre aberturas do app e sai no X à direita.
- **Preto por cima de tudo**: a janela é criada na camada do próprio serviço de acessibilidade (`TYPE_ACCESSIBILITY_OVERLAY`, base layer 311000), que fica **acima da barra de status (151000) e da de navegação (241000)** — o celular fica preto sem relógio, ícones nem botões. Sem o serviço conectado o app cai para a sobreposição comum (`TYPE_APPLICATION_OVERLAY`), que cobre só o conteúdo dos apps; nesse modo as barras continuam à mostra, e a janela sobe para a camada de cima sozinha quando o serviço reconecta.
- **Status da tela preta** (engrenagem ao lado do botão): responde "a tela preta está ativa na tela principal? Sim/Não" lendo a janela de verdade, não o botão — dá para conferir do Smart Connect se o celular está coberto, e se o sistema fechar a janela o status muda sozinho. A mesma resposta aparece como linha de status embaixo dos botões.
- **Vigia do copiloto (notificação)**: uma notificação permanente "Copiloto ativo" com a **hora da última oferta** e um cronômetro desde ela — o cronômetro é desenhado pelo sistema a partir do horário gravado, então **continua contando mesmo se o Android matar o app**. Separadamente, cada leitura remarca um alarme `RTC_WAKEUP` (`setAndAllowWhileIdle`, sem pedir `SCHEDULE_EXACT_ALARM`); passando de **10 min sem ler**, o alarme acorda o app e o aviso sonoro aparece no canal de importância alta "Leitor parado" ("Nenhuma oferta lida há X min"). Uma leitura nova apaga o aviso. Pede `POST_NOTIFICATIONS` (Android 13+): enquanto faltar, o Copiloto mostra **Permitir** ao lado do status da vigia. Ela acompanha o copiloto — desligar o copiloto, parar o serviço ou perder a acessibilidade cancela notificação e alarme.
- **Vigia do leitor**: se uma captura ou o OCR nunca responder, o leitor se destrava sozinho em 20 s (antes ele podia ficar travado até reiniciar o app), e a aba Copiloto mostra a hora da última oferta lida.
- **Status honesto do serviço**: o Copiloto separa "acessibilidade ligada no sistema" de "serviço conectado" — antes a tela dizia "ativo" com o serviço parado, e o leitor parecia ligado enquanto nada era lido.
- **Aviso de otimização de bateria** no Copiloto: enquanto o Android puder matar o app para economizar energia, a tela avisa e oferece o botão que pede para tirar o Ponto Verde dos apps restritos — foi o gerenciador de bateria que derrubou o copiloto no teste.
- **Recusa automática (experimental)** em Ajustes → Avançado → Opções de desenvolvedor: recusa ofertas vermelhas após 5 s se você não tocar no card. O card mostra um contador regressivo ("Recusa automática em 5s...") para você saber que está prestes a recusar. Funciona também com prints (modo "Ler qualquer app") para você testar sem afetar sua taxa de aceite no Uber/99.
- **Log de treino** (opcional): para cada leitura grava a imagem recortada, o OCR bruto, o que o parser entendeu e a avaliação — exportável em ZIP para `Download/Ponto Verde/`. É o material para calibrar o parser com ofertas reais.
- **Corretor IA opcional** (NVIDIA Nemotron): quando o parser não entende, manda o OCR bruto para a API e usa o JSON devolvido. Desligado por padrão; sem API key o app não abre conexão.

## Lacunas conhecidas

Ver [../paridade.md](../paridade.md) e [../diferencas.md](../diferencas.md).
Resumo: o parser de OCR ainda é heurístico e precisa de calibração com ofertas reais;
turno, recibos, backup e exportação ainda não existem.

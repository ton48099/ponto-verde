# Ponto Verde 0.2.8

## Versão de presente

Build de release preparado para instalar em outro aparelho, com as ferramentas de
diagnóstico fora do caminho:

- **Log de treino desligado e apagado.** O build de release não grava imagem/OCR de
  treino, esconde a seção "Log de treino" das Opções de desenvolvedor e apaga o que
  tiver sobrado de uma instalação de teste ao abrir o app.
- **Print das ofertas ligado por padrão.** As capturas das ofertas continuam
  disponíveis em Ajustes → Dados e no detalhe de cada oferta.
- **Botão "leitura errada" escondido.** Ele só faz sentido com o log ligado.
- **Guardar texto lido desligado.** O texto bruto do OCR não é mais gravado.
- **Sem internet e sem IA.** O app segue local, sem `INTERNET` e sem chaves de API.
- O build de **debug** continua com log de treino, texto bruto e as opções de
  calibração para testes.

O APK é assinado com a mesma chave das versões anteriores, para atualizar por cima
de uma instalação existente por sideload.

## Instalação

Baixe o APK e instale no Android 11+. As permissões continuam as mesmas:
acessibilidade (ler as ofertas), sobreposição (cartão flutuante) e notificações
(vigia do copiloto, opcional).

# Ponto Verde 0.2.7

## Sobre
Avaliador local de ofertas de corrida para Android. Lê a oferta que aparece na tela dos apps de motorista (Uber, 99, inDrive, iFood, Taxi Machine, Regional), calcula R$/km e R$/h, pinta um cartão com a cor da oferta e guarda tudo num histórico local, dia a dia.

## Novidades na versão 0.2.7

- **Corretor IA removido.** O app lê só com o parser local. Saíram a tela de configuração da NVIDIA, o código da chamada de rede e as chaves `corretor_ia`, `ia_sempre`, `nvidia_api_key`, `nvidia_modelo` e `nvidia_endpoint` — a chave antiga é apagada das preferências ao gravar. O app não pede mais `INTERNET` nem `ACCESS_NETWORK_STATE`.
- **Aviso de inatividade removido.** Não há mais notificação "O copiloto parou de ler", com som ou vibração. Continuam a notificação permanente "Copiloto ativo" (hora da última oferta) e o alarme que acorda o app para religar a acessibilidade quando o sistema a desliga no DeX.

## Instalação
Baixe o APK abaixo e instale no seu Android (requer Android 11+).

## Permissões necessárias
- **Acessibilidade:** para ler ofertas dos apps de motorista
- **Sobrepor janelas:** para mostrar o cartão flutuante sobre a tela
- **Notificações:** para o vigia do copiloto (opcional)

## Correções na versão 0.2.6

Foco: o copiloto sobreviver ao Samsung DeX, onde o sistema matava o processo e
o serviço de acessibilidade não voltava sozinho.

Análise de 45.999 leituras reais (13–24/11, Motorola Edge 20 Pro): 1.038
ofertas classificadas (606 Uber, 432 99), 156 chamadas ao corretor IA e 33
ofertas recuperadas por ele — o Nemotron ainda ficava na 0.2.6 (removido na 0.2.7). O mesmo log mostrou 79.135
prints (11 GB) e 91.999 arquivos de treino (8,5 GB) em 12 dias, quase todos de
tela que não era oferta.

Nova rodada em 25/11 (2.003 leituras, 11:42–16:34): 79 ofertas, 8 chamadas à IA
(2 usadas) e 123 prints. A poda do log e o print só de oferta seguraram o
crescimento; o caso novo foi o embarque de 0 km.

- **Embarque de 0 km.** Quando o motorista já está no ponto, o card mostra
  "1 min 0 km" e o parser descartava esse par. Sobrava só o trecho, e a IA leu
  o ganho do dia (R$ 49,72) como valor em vez da oferta (R$ 8,38). Agora o par
  de 0 km vale como embarque quando há "Aceitar"/"Tenho interesse"/"Recusar"
  ou tarifa por km; sem esses sinais, continua sendo navegação e não
  classifica. O valor é escolhido pela tarifa (2,99 × 2,8 km ≈ R$ 8,38).
- **Resposta da IA conferida pela tarifa.** Se o valor devolvido não bate com
  tarifa × km total (tolerância de 50%), o app recusa em vez de mostrar card
  verde errado. O prompt também proíbe usar o ganho do dia e pede duração e
  distância da mesma linha do OCR.
- **OCR: "1l minutos3.4 km" e "6.,4 km".** O primeiro vira 11 min / 3,4 km;
  antes a IA lia 1 min e a oferta era descartada pela sanidade de 200 km/h. O
  segundo vira 6,4 km (separador duplicado pelo OCR).
- **Print só de oferta.** O print era salvo antes de saber se a leitura era
  oferta. Agora só oferta classificada gera JPG; mapa, histórico e navegação
  não ocupam mais espaço.
- **Log de treino com teto.** 2.000 eventos (~380 MB), podando os mais antigos
  em segundo plano a cada minuto; leitura marcada como errada nunca é apagada.
  Antes o log crescia sem limite (8,5 GB em 12 dias).
- **Keepalive do DeX.** O app declara `com.samsung.android.keepalive.density` e
  `configChanges` na tela principal. Com isso o processo sobrevive à entrada e
  à saída do modo desktop (antes o sistema matava com
  `proc_dex_display_disabled`). Validado no S10e: mesmo processo antes e depois
  de desligar/ligar o DeX.
- **Vigia sempre armado.** O alarme de 10 min agora é marcado mesmo quando ainda
  não houve nenhuma leitura; antes, sem leitura, ele nunca era marcado e o app
  não acordava depois de morto.
- **Religamento automático.** Quando o serviço cai, o vigia acorda em 30 s e
  tenta religar a acessibilidade por dois caminhos: direto
  (`WRITE_SECURE_SETTINGS`, concedido uma vez por adb) ou pelo Shizuku. Se o
  componente foi removido da lista pelo usuário, o app respeita e não religa.
- **O alarme não é mais cancelado na queda do serviço.** O `onDestroy` só
  desliga o vigia quando a captura está desligada no app ou quando o componente
  saiu da lista do sistema.
- **Acessibilidade desligada pelo sistema.** No DeX, remover um display pode
  zerar `accessibility_enabled`; o app agora detecta e se recupera sozinho.

Para liberar o caminho direto (opcional, uma vez por aparelho):
`adb shell pm grant com.pontoverde.app android.permission.WRITE_SECURE_SETTINGS`

## Correções na versão 0.2.5

Depois de 18.670 leituras novas no aparelho (09–12/11), o erro deixou de ser
"tela sem oferta" e passou a ser **qual número da tela é o valor** e **quanto é
a distância**. Em 18.629 leituras automáticas, as ofertas classificadas subiram
de 338 para 344 (7 recuperadas, 1 descartada que já estava errada), o valor
mudou em 35 e a distância em 44.

- **Valor conferido com a tarifa por km.** O app mostra "Est. de R$1,88/km"
  (Uber) ou "R$2,74/km" (99). O valor da oferta é ≈ tarifa × km total, então o
  parser escolhe o número da tela que fecha com essa conta. Isso resolve o
  **ganho do dia** no topo (R$ 151,26 lido como oferta), a **tarifa base**
  ("R$1,00 Tarifa base dinâmica") e os bônus ("R$2,76 por embarque", "R$2,00 a
  mais por corrida"), que já foram usados como valor. Com a tarifa visível, o
  valor passou a bater em 292 de 292 leituras (antes, 226 de 287).
- **Dígito perdido na distância.** "4 min•l8 km" é 1,8 km e "23 minutosl1.0 km"
  é 11,0 km. A regra é física: acima de 120 km/h num número sem vírgula, o
  decimal caiu; acima de 200 km/h em qualquer número, também.
- **"5.4 m" que era 5,4 km.** Quando o OCR troca "km" por "m" no desembarque, a
  distância em metros daria 20 m/h — aí o número volta a ser km.
- **Minuto com dígito grudado.** "86min•1.5 km" é 6 min (86 min daria 1 km/h).
- **Corretor IA só com ao menos um par.** Tela de mapa, histórico e
  "Oportunidades" não têm duração+distância e não vão mais para a rede — uma
  delas voltou da IA como oferta de R$ 17,85. Oferta com uma linha só (o OCR
  perdeu a outra) continua indo para a IA.
- **Desembarque abaixo de 100 m não classifica**, e o resultado da IA passa
  pela mesma sanidade (km mínimo e velocidade máxima).

## Correções na versão 0.2.4

Depois de 15.188 leituras reais no aparelho, ficou claro que o erro não era o valor:
era classificar **tela sem os dois trechos** como oferta.

- **Regra das três linhas no parser.** A oferta só é classificada quando existem as
  três linhas do card: o valor em cima, o **embarque** e o **desembarque**, cada
  trecho com duração + distância na mesma linha. Faltando qualquer uma, devolve
  `null` (vai para o corretor IA se estiver ligado, ou é ignorada). Nos logs, isso
  zerou falsos positivos de **Oportunidades** (154 leituras), **Cheguei no
  embarque** (9), **histórico/reservas** (2) e **Descubra**; 297 leituras reais
  continuaram valendo e 193 foram descartadas.
- **Embarque em metros.** O 99 às vezes mostra `4 min (731 m)`; agora vira 0,731 km
  em vez de perder a linha.
- **Mais OCR quebrado corrigido:** `mninutos` → minutos, `1l min`/`I min` → 11/1 min,
  `13.6 kmn` → km e `19.l` → 19.1.
- **Reservas separadas no Início.** Abaixo do saldo líquido do dia aparecem
  **combustível** (litro ÷ consumo × km) e **manutenção** (reserva por km × km), para
  separar o dinheiro que é do carro do dinheiro que é seu.

## Correções na versão 0.2.3

Números de um log real de uma manhã (722 leituras, 07:17–08:21): 36 ofertas de
verdade, 5 falsos positivos e 662 telas de mapa enviadas à IA sem necessidade.

- **Falso positivo em tela que não é oferta.** O 99 em "Passageiro a caminho" (o `2`
  do velocímetro virava `2 km` e a nota `4,92` virava o valor) e o histórico
  "Descubra" da Uber (R$ 38,75 · 22,4 km) passavam pelo filtro e viravam cartão
  **verde** com R$/h = 0, porque a duração ficava zerada. Agora oferta exige
  **distância e duração maiores que zero**; sem minutos, não é oferta.
- **A IA só é consultada quando o texto tem "R$".** Na mesma manhã, 662 das 671
  chamadas à IA eram telas de mapa/navegação, só para ela responder
  `{"oferta": false}` — 662 requisições (e 662 eventos de log) por nada. O filtro
  barato `pareceOferta` agora exige um valor em reais antes de gastar rede.
- **Prompt do corretor mais rígido:** corrida em andamento (`Valor da corrida`,
  `Passageiro a caminho`, navegação, `Buscando`), histórico, ganhos e promoções não
  são oferta; a nota do passageiro (`4,92 · 552 corridas`) não é o valor; sem "R$"
  no texto → `{"oferta": false}`.
- **Botão "⚠ leitura errada" no cartão.** Marca o evento do log no calor do momento
  (`leitura_errada: true` + `marcada_em` no JSON) e anota o arquivo em
  `log_treino/marcadas.txt`. As Opções de desenvolvedor mostram quantas leituras
  foram marcadas.
- **Shizuku (experimental).** Em Opções de desenvolvedor, "Religar acessibilidade"
  usa o shell do Shizuku para reativar o serviço do Ponto Verde sem passar pelas
  configurações do sistema. Sem o Shizuku instalado ou rodando, o app continua
  funcionando normalmente e a acessibilidade volta pelas configurações. Validado no
  aparelho (o serviço reconecta após a acessibilidade ser desligada).

## Correções na versão 0.2.2

- **O cartão parou de piscar quando o card da Uber pisca.** O card da oferta na Uber se redesenha a cada ~0,4 s; cada redesenho gerava um evento e o leitor escondia o nosso cartão para tirar o print, mostrava de novo, e assim por diante — na prática o cartão configurado para 5 s durava menos de 1 s. Agora:
  - enquanto o nosso cartão está na tela, o leitor **não captura** (nada de esconder/reescrever);
  - a **mesma oferta** lida de novo em até 15 s não abre outro cartão nem grava outra linha no histórico/log (log: `mesma oferta de agora há pouco; cartão e histórico mantidos`).
  - Medido no aparelho: cartão na tela por ~5 s, sem piscar; oferta diferente abre cartão novo normalmente.
- **Texto de permissão mais honesto.** "Acessibilidade ligada, mas o serviço está parado" virou "Acessibilidade ligada; o serviço está religando (toque para abrir as configurações)". O Android religa o serviço sozinho no primeiro evento de outro app; o texto antigo assustava sem motivo. A linha agora é clicável e leva direto ao ajuste do sistema.
- `LogTreino` passa a gravar a versão do app a partir do `BuildConfig.VERSION_NAME` (antes ficava fixa no código).

## Correções na versão 0.2.1

- **Modelo padrão do corretor IA trocado para `nvidia/nemotron-3.5-bolt-e4b`.** O padrão anterior (`nemotron-3-ultra-550b-a55b`) devolvia conteúdo vazio com `max_tokens=300`, então o botão **Testar conexão** falhava mesmo com a chave certa.
- Escolha feita por benchmark com 11 cartões reais e sintéticos: o **bolt** acertou todos (incluindo `lhe55 min` → 55 min, milhar rejeitado, `Est. de R$/km` ignorado, surge e não-oferta) em 0,45–2,0 s.
- `nemotron-3-super-120b-a12b` devolve 404 nessa conta; `deepseek-v4.1-flash`, `gpt-oss-20b` e `glm-5.3-flash` estouram 60 s — por isso não são o padrão.

## Novidades na versão 0.2.0

### Log de treino
- **Registrar cada leitura** (Ajustes → Avançado → Opções de desenvolvedor) grava, para cada oferta lida:
  - a imagem recortada que o OCR enxergou (`.jpg`);
  - o texto bruto do ML Kit, o que o parser entendeu, a avaliação final e a resposta da IA (`.json`).
- **Exportar ZIP para Downloads** junta tudo em `Download/Ponto Verde/`.
- **Compartilhar ZIP** manda por WhatsApp, Drive ou e-mail.
- Serve para calibrar o parser com ofertas reais: quando uma leitura erra, dá para ver exatamente o que a tela mostrava e o que o OCR devolveu.

### Corretor IA (opcional, NVIDIA Nemotron)
- Quando o parser local não entende a oferta (ou em toda leitura, se ligado), manda o OCR bruto para a API da NVIDIA e usa o JSON devolvido.
- Chave, modelo e endpoint configuráveis; padrão `nvidia/nemotron-3.5-bolt-e4b`.
- Botões **Testar conexão** e **Listar modelos da conta**.
- Desligado por padrão. Sem API key, o app não abre conexão.

### Leitura e copiloto
- **Bolha PV = leitura forçada:** tocar na bolha captura a tela na hora e mostra o cartão (antes abria o app).
- **Vigia do leitor:** se uma captura ou o OCR não responder, o leitor se destrava sozinho em 20 s.
- **Vigia do copiloto:** notificação com a hora da última oferta e alarme quando passa 10 min sem ler.
- **Recusa automática (experimental):** recusa ofertas vermelhas após 5 s, com contador no cartão; funciona também no modo "Ler qualquer app".

### Tela preta OLED
- Cobre a tela inteira, inclusive barra de status e navegação, quando o serviço de acessibilidade está conectado.
- Sai no X cinza à direita; não liga sozinha com o app.

## Testes
66 testes de unidade na JVM (bordas do avaliador, alertas, parser, custos, meta do dia e ofertas reais).

## Privacidade
O app não pede permissão de internet: não há corretor IA, nada é enviado para fora do aparelho e nenhuma chave de API é guardada. A imagem capturada é reciclada após o reconhecimento; o texto só é guardado se você ligar "Guardar texto lido", e o log de treino só grava se você ligar "Registrar cada leitura".

## Desenvolvimento
Kotlin + Jetpack Compose nativo, sem dependências de runtime além do ML Kit. Build com Gradle 9.6 + AGP 9.4, `compileSdk 37`, `targetSdk 36`, `minSdk 30`.

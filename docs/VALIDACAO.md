# Validação local • BigBang Fishing 0.2.0

## Servidor Fabric

Executados `./gradlew --offline build runGametest` e uma segunda execução de `./gradlew --offline runGametest` no mesmo diretório de laboratório. Minecraft 1.21.1, Fabric Loader 0.20.1, Fabric API 0.116.19, Java 21. Os dois processos concluíram o GameTest. Os 13 testes JUnit passaram.

Dois jogadores simulados pelo GameTest, conexão embarcada, mundo descartável e área fictícia. Um deles abriu `/pesca`, clicou em Pegar vara básica, emitiu outra por `/pesca pegar` e ativou uma vez por `/pesca iniciar`. Sem movimento, clique ou novo comando dele durante a medição. Intervalo e piso reduzidos em memória para 1 s, capacidade 4. O GameTest acelera os ticks. A coluna de segundos representa tempo de jogo a 20 TPS, não duração de relógio.

| Ticks após iniciar | Segundos de jogo | Cesto | XP vara A | XP vara B |
|---:|---:|---:|---:|---:|
| 0 | 0 | 0 | 0 | 0 |
| 20 | 1 | 1 | 1 | 0 |
| 40 | 2 | 2 | 2 | 0 |
| 60 | 3 | 3 | 3 | 0 |
| 80 | 4 | 4 | 4 | 0 |
| 100 | 5 | 4 | 4 | 0 |

A confirmação de venda zerou o cesto uma vez. A sessão retomou e a vara A chegou a 5 XP. Trocar para B encerrou A. Uma terceira vara, pedida após remover A, nasceu com zero XP. B ganhou dois ciclos e somou ao mesmo cesto. A reapareceu com 5 XP e chegou a 6 mesmo com o inventário cheio, que bloqueou nova emissão. Ao sair do píer a sessão terminou e a vara lançou o anzol vanilla. B passou para o segundo jogador e chegou a 3 XP, com um peixe na segunda conta. Após invocar o evento de desconexão, 45 ticks sem novo saldo ou XP. A morte também encerrou uma nova sessão.

O atalho disparou pelo callback Fabric da mão principal e abriu a página de evolução sem arremessar. A secundária não reabriu a página. Também foi conferida a conservação do anzol já lançado. As mensagens de barra de ação foram registradas na chamada de envio. Não houve mensagem a cada peixe. O teste recusou selo antigo e uma segunda sessão com cópia contemporânea. Para o teste de compra foram atribuídas 100 fichas fictícias. Trocar a vara durante a confirmação não cobrou. A compra correta consumiu 50 uma única vez e aplicou Velocidade 1 à vara A. O próximo processo releu o ItemStack serializado e os arquivos reais do laboratório, com 6 XP, Velocidade 1, quatro peixes, 50 fichas e zero sessões. Não houve reconexão de uma conta humana.

## Regras e gravação

Os testes determinísticos cobrem intervalo efetivo de 70 s contra 90 s, desbloqueios, teto, compra repetida e revisão antiga, sorteio extra de dois peixes por 1 XP, última vaga, pausa, preservação da capacidade pessoal e reaplicação idempotente de uma gravação interrompida. Com a mesma sequência de 100 mil ciclos e semente 73, os dourados passaram de 1.995 na vara básica a 2.758 com Sorte 4. Os demais testes exercitaram recibos e falhas com adaptadores simulados.

## Cliente e Addons

- [Renderização com os recursos](cliente.png) e [fallback sem eles](vanilla.png). Cliente Minecraft 1.21.1 real em display virtual isolado. A tela de prova usa o renderizador de itens do jogo com os contextos de inventário e mão direita e força o predicado de arremesso em cada par. Confere o sprite efetivo antes da captura. Não são screenshots de uma partida conectada.
- Reproduzir com `xvfb-run -a ./gradlew --offline runPreview -Pvisual` e depois `xvfb-run -a ./gradlew --offline runPreview`. O código de prova só existe em `src/preview`, fora do JAR dedicado. [Ampliação sem interpolação](vara.png).
- O Addons foi compilado também em cópia isolada do commit 050a97b com os seis recursos visuais. O primeiro recorte sem os dados de temporada falhou em cinco verificações de conteúdo. Com os arquivos de temporada do mesmo commit, a compilação passou nos 173 testes. O JAR isolado em `build/visual/big-minecraft-addons-0.8.6+pesca.1.jar` não inclui edições locais de diálogos e missões. Cada um dos seis arquivos foi conferido byte a byte contra o checkout. O build do checkout também passou.
- Faltam teste visual no celular do pack completo, Shift e avisos em uma conexão cliente-servidor real, NPC, permissões externas, política do proxy e pagamentos contra provedores isolados. A área real continua desativada. Não foi feito deploy.

## SHA-256 local

- `build/libs/bigbangfishing-0.2.0.jar` — `47c2bb676b15e4f39426a4dacb6664677c0b4779e30d77a1aae4814cd089cbcf`
- `build/visual/big-minecraft-addons-0.8.6+pesca.1.jar` — `a0e83f12120d0f14ae960f12bce9adb78a001d98c777bcc3879db1ab3d69524f`

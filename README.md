# BigBang Fishing 0.3.5

Pesca automática para o BigMonCraft com vara evolutiva, cesto virtual por jogador e loja de fichas. O servidor valida o local, o arremesso e as capturas. A área vem desativada por padrão.

## Compilar

Use o JDK 21. Na raiz do projeto, execute `./gradlew build runGametest` ou `gradlew.bat build runGametest` no Windows. A primeira execução baixa as dependências. O JAR geral fica em `build/libs/bigbangfishing-0.3.5.jar`. As integrações opcionais com outros mods não são necessárias para compilar e testar o núcleo.

Mod Fabric para servidor dedicado, Java 21, Minecraft 1.21.1, Loader 0.20.1 e Fabric API 0.116.19+1.21.1. O piloto restrito é `build/libs/bigbangfishing-0.3.5+piloto.1.jar`, gerado com `./gradlew --offline -Ppilot build runGametest`. Ele lê um único UUID canônico de `config/bigbangfishing-pilot.txt` ao iniciar. Sem UUID válido, bloqueia o acesso. O laboratório usa um UUID fictício em run-pilot-lab. A compilação sem `-Ppilot` gera o JAR geral, sem essa restrição. Não usar o JAR geral no piloto. Instalação somente no servidor. A vara usa o item vanilla. A skin é opcional e faz parte do Big Minecraft Addons. Não há outro mod de cliente para instalar.

## Primeira configuração em homologação

1. Use uma cópia descartável do mundo e serviços isolados. Na primeira inicialização o mod cria `config/bigbangfishing.json`. A área e o dinheiro começam desligados. Novos arquivos habilitam as ofertas de fichas se as APIs estiverem presentes. [Exemplo com área desligada](docs/bigbangfishing.json).
2. Confirme os blocos dos dois cantos do **Píer de Pesca** no Porto dos Sinos. O local aprovado fica no píer comprido vizinho ao de nascimento. A barraca azul e branca é a loja. Para AFK, delimite apenas a passarela longa depois da curva, com água dos dois lados, excluindo chegada e barraca. Antes de ligar, confira as duas quinas no deque e as alturas no mundo correto. Não use a câmera como referência. Preencha `area.dimension`, os mínimos `x1,y1,z1`, os máximos `x2,y2,z2` e `enabled=true`. Todos os limites são inclusivos. Vale o bloco dos pés, inclusive a altura de quem pula. O exemplo [exemplo-teste.json](exemplo-teste.json) usa um volume fictício de 100 60 100 até 110 75 110 no overworld, reservado a ensaios.
3. Como jogador autorizado use `/pesca recarregar`. A resposta mostra a área e a disponibilidade das integrações, o número de ofertas e seu teto de cesto. A recarga valida antes de substituir, encerra as sessões e invalida as telas antigas. Com entrega em curso, aguarde. Se a configuração inicial falhar, corrija o arquivo e recarregue.
4. Para um NPC dedicado do BigBangEssentials, habilite o módulo de NPCs conforme a documentação local e configure a ação de jogador com `/npc command <id-do-npc> pesca` ou `/npc command <id-do-npc> pesca loja`. Requer `bigbangessentials.npcs.edit` e substitui a ação desse NPC. Registre a ação anterior. Nenhum NPC foi alterado. O comando direto funciona sozinho.

## Jogar

Com a Vara do Porto na mão principal, mire na água e clique com o botão direito uma vez. A sessão só começa quando a boia chega à superfície livre. Outro clique recolhe. O menu e o comando também arremessam. O volume configurado limita o bloco dos pés do jogador. A água pode estar ao lado do deque. O voo expira após 80 ticks e o limite de distância é de 32 blocos. Mirar para cima, bater no piso ou perder a água impede a captura.

A boia usa o tipo de entidade vanilla e identifica o jogador como dono da linha. Ela permanece na água durante a pausa por cesto cheio. Não há mordida, puxão, loot físico nem desgaste no modo automático. Após o aviso inicial ou de retomada, a barra de ação espera 50 ticks e alterna Pescando., Pescando.. e Pescando... a cada 10 ticks. O indicador não roda no voo nem na pausa. O término remove a boia e exibe um único aviso para quem continua conectado.

| Entrada | Ação |
|---|---|
| `/pesca` | Abrir Pesca, ver estado, atualizar, ir ao píer ou parar e navegar |
| `/pesca pegar` | Pegar uma nova Vara do Porto dos Sinos, grátis e sem limite de quantidade. Exige um espaço vazio |
| `/pesca iniciar` | Arremessar na direção da mira, seguindo as mesmas regras do clique |
| `/pesca parar` | Encerrar imediatamente |
| `/pesca estado` | Consultar progresso, motivo da pausa ou recibo e quantidade |
| `/pesca cesto` | Consultar peixes virtuais por espécie, raridade e valor |
| `/pesca loja` | Vender tudo por fichas ou dinheiro, trocar fichas ou consultar entrega |
| `/pesca vara` | Ver nível, XP, efeitos e comprar melhorias |

**Shift + clique direito** com a vara especial na mão principal abre a evolução dela, mesmo fora do píer. O atalho não lança nem recolhe o anzol. O clique normal usa a pesca vanilla com vara comum ou fora do píer. Não há interceptação de ataque. Use `/pesca vara` para o mesmo menu. Uma vara vanilla sem registro permanece comum.

**Perdeu a vara?** Use **Pegar vara básica**. Cada emissão cria outra série de nível 1. Se encontrar a anterior, equipe-a para usar novamente o XP e as compras daquela série. Trocar a vara encerra a sessão. Inicie de novo com a desejada. Nenhuma emissão consome ou redefine o saldo. O cesto, a expansão do cesto e as fichas continuam com o jogador.

![Cliente de teste com os modelos do Addons](docs/cliente.png)
[Comparação sem o visual](docs/vanilla.png) · [Pixel art original em escala ampliada](docs/vara.png)

O cliente compatível usa `PhoneMenus.openCards` do Addons. Nos demais casos há um baú de três linhas com ícones vanilla. Clique esquerdo simples. Cada confirmação vale uma vez. Desde a 0.3.5, capturas durante a confirmação preservam a compra de preço fixo, inclusive melhorias e ingressos. Se o cesto mudar durante uma venda, confira o novo total e confirme novamente. O servidor limita ações a uma por quatro ticks. Permissões opcionais via Fabric Permissions API, `bigbangfishing.usar` com nível padrão 0 e `bigbangfishing.admin` com nível 2. Sem a API valem os níveis vanilla.

O botão **Ir ao píer de pesca** executa `/warp pesca` como o próprio jogador. Requer o destino `pesca` no Essentials e a permissão `bigbangessentials.warps.pesca` além do acesso a `/warp`. Após a curva, mire na água com a Vara do Porto e clique com o botão direito. O teleporte não arremessa a vara.

Só a captura exige o píer. A consulta e a loja funcionam em outros locais. Sair, trocar de vara, recolher, morrer, entrar em espectador ou desconectar encerra a sessão. A barra de ação avisa ao iniciar, encher, retomar e parar, com o motivo. As capturas individuais não geram mensagens. O cesto cheio pausa até a venda. Uma reserva externa suspende capturas até sua resolução. A sessão ativa retoma no próximo ciclo se ainda elegível. Desconexão e reinício descartam o progresso parcial. Nenhum tempo offline. O servidor verifica apenas sessões ativas e mede o tempo em ticks, com 20 ticks por segundo nominal.

Confira a política AFK do servidor e do proxy. Uma expulsão encerra a pesca. O mod não simula movimento ou atividade.

## Balanceamento inicial

Um ciclo a cada 15 segundos e cesto inicial de 10.000. Cada ciclo que produz peixe soma **1 XP à vara**, inclusive com captura dupla. Pausas e tempo offline não rendem XP. A curva `xpCurve` lista o XP total para cada nível de 2 a 15 (10, 25, 45, 70, 100, 140, 190, 250, 320, 400, 500, 620, 760 e 920). Em `unlock`, os níveis 1, 5, 10 e 15 liberam as quatro compras de cada eixo. O nível por si só não concede bônus. A loja mostra efeito atual, próximo efeito, nível exigido e preço. A confirmação verifica de novo a vara na mão, sua revisão, a conta e o saldo.

| Espécie | Raridade | Peso inicial | Fichas ou coins por peixe |
|---|---|---:|---:|
| Sardinha | Comum | 80 | 1 |
| Robalo | Incomum | 18 | 2 |
| Dourado | Raro | 2 | 6 |

Edite `fish` com até 24 chaves estáveis. A chance equivale ao peso dividido pela soma dos pesos após aplicar o bônus aos registros `rare=true`. Preserve as chaves de espécies já capturadas. Uma espécie ausente bloqueia a venda até restaurar o catálogo. As fichas só existem na conta da pesca. Vender por dinheiro consome o mesmo cesto e não concede fichas.

| Melhoria | Efeito por compra | Custos em fichas |
|---|---|---|
| speed | −2 s, piso configurado em 7 s | 50, 125, 300, 650 |
| extra | +4 pontos percentuais de chance de mais um peixe | 65, 160, 380, 800 |
| luck | +10% do peso base das espécies raras | 80, 200, 500, 950 |
| size | +5 vagas pessoais em Cesto | 40, 100, 250 |

Cada `step` define o efeito e a quantidade de preços em `costs` limita os patamares. A velocidade final padrão é 7 s. O arquivo exige que o último patamar respeite `floorSeconds`. Captura extra faz um segundo sorteio independente apenas se couber. Limite de configuração de 50% para esse bônus e de +100% para peso raro, sempre com pelo menos uma espécie não rara. A capacidade dispensa nível de vara.

## Compras durante a pesca

O contador persistente `catchCycles` começa em zero nos arquivos anteriores. Cada ciclo produtivo incrementa esse contador, a revisão da conta e o XP e a revisão da vara em uma única transação. O peixe extra não conta um segundo ciclo. O servidor aceita diferenças de revisão somente se todas corresponderem a capturas e o saldo continuar igual. Para evoluir, também confere série, selo, melhorias e avanço de XP da mesma vara. Mudança de saldo, pedido pendente ou troca de vara durante uma evolução invalida a oferta. Ao vender, a revisão continua estrita para evitar vender peixes fora da confirmação.

## Como ler o cesto e a loja

[Pesca e cesto](docs/pesca-cesto.png) · [Loja com 0 e 900 fichas](docs/loja-fichas.png)

[Evolução](docs/evolucao.png) · [Sem vara](docs/sem-vara.png) · [Saldo parcial](docs/saldo-parcial.png)

A tela de evolução mostra apenas a vara equipada. Pegue uma vara básica no menu Pesca e expanda o cesto no próprio Cesto. Na loja, o aviso vermelho mostra quantas fichas faltam. Com 300 fichas e limite diário livre, é possível comprar o ingresso de Safári, mas faltam 300 fichas para o Ingresso de Dungeon nos preços padrão.

As prévias usam cartões gerados pelo GameTest com dados fictícios e renderizados pelas classes PhoneCards e PhoneScreen do Addons num cliente Minecraft isolado. O teste de tela não se conectou ao servidor público. Na barra de ação, o texto de pesca aparece em turquesa, os pontos em dourado e a contagem atual em branco.

O cesto mostra quantos peixes você tem, quantos ainda cabem e o valor que recebe se vender tudo. O saldo inclui só fichas já disponíveis. Cada espécie mostra quanto vale um peixe e o total da espécie. Por exemplo, 29 sardinhas a 1 ficha, 5 robalos a 2 e 1 dourado a 6 rendem 45 fichas. Com 900 fichas de saldo, o campo **Após vender** mostra 945 fichas. Essa projeção aparece em Pesca, Cesto, Loja e na confirmação. O saldo só muda após confirmar a venda.

Na loja, cada oferta calcula a quantidade que você pode comprar agora com o saldo disponível, descontando o que já comprou hoje e respeitando lotes inteiros. Todos os pacotes de uma modalidade compartilham o mesmo limite. Cada Ingresso de Dungeon também requer uma vaga. Os ingressos de Safári são virtuais. Cada clique de compra abre a confirmação de um lote. A cotação não soma o valor de peixes ainda no cesto. A tela de confirmação lista a operação antes de cobrar.

## Dados e visual

A conta continua em `<mundo>/bigbangfishing/<UUID>.json`. A vara fica em `rods/<série>.json` dentro do mesmo diretório, sem dono. O item contém a série e um selo. XP e níveis vêm exclusivamente do arquivo. Uma série só permite uma sessão. A ativação renova o selo na mão e no servidor, bloqueando cópias anteriores. Duas cópias idênticas antes de ativar são indistinguíveis. A primeira a ativar prevalece. O saldo não acompanha a transferência física. Nenhuma regra comercial nova.

O diário `commit.json` guarda as duas imagens finais antes de aplicar uma captura ou compra. O próximo início reaplica um diário interrompido sem somar novamente. Não exclua esse arquivo manualmente. A rotação do selo e o salvamento vanilla do inventário estão em sistemas separados. Uma queda abrupta ou restauração parcial entre eles pode deixar o item com selo antigo. Preserve o registro da série e reconcilie backups juntos. O mod não reassocia uma cópia automaticamente. Dados legados de XP e melhorias de vara da versão 0.1 ficam preservados na conta para auditoria, sem atribuição automática a séries novas. O nível de cesto anterior é mantido. Consulte o exemplo atualizado ao migrar preços antigos.

O Addons recebe seis arquivos em `src/client/resources/assets`. O modelo de `minecraft:item/fishing_rod` reconhece apenas `custom_model_data=731301`, considera `cast` e volta ao visual vanilla a partir de 731302. Há três modelos auxiliares e duas texturas originais 32×32 em `bigminecraftaddons`. Madeira escura, linha turquesa, carretilha dourada e boia de farol. A fonte da arte está em `docs/arte.mjs`. Pacotes de recursos com prioridade maior podem substituir o modelo. Restaurar o visual anterior não altera registros do servidor.

## Loja e cesto configuráveis

Edite **`config/bigbangfishing.json` na raiz do servidor** e use **`/pesca recarregar`** com permissão administrativa. Não é preciso compilar ou reiniciar para trocar ofertas, preços, quantidades, limites diários ou capacidades. Uma recarga válida encerra sessões e invalida as telas antigas. Falha de validação mantém o último conjunto válido. Faça backup antes de editar.

O trecho abaixo mostra três ofertas. Substitua esses campos no arquivo de exemplo completo. O custo é o total do pacote em fichas.

```json
{
  "capacity": 10000,
  "mareCapacity": 12500,
  "farolCapacity": 15000,
  "auroraCapacity": 20000,
  "safari": true,
  "dungeon": true,
  "safariDaily": 2,
  "dungeonDaily": 1,
  "offers": [
    {"id":"safari","type":"safari","enabled":true,"quantity":1,"cost":300},
    {"id":"dupla","type":"safari","enabled":true,"quantity":2,"cost":580},
    {"id":"dungeon","type":"item","item":"bigminecraftaddons:ticket_de_expedicao","enabled":true,"quantity":1,"cost":600}
  ]
}
```

- Adicione ou remova linhas da lista, até nove. `offers: []` esvazia o catálogo. `enabled: false` exibe uma oferta desativada. Os IDs são únicos com 1 a 32 letras minúsculas, números, hífen ou sublinhado. Os IDs das melhorias, `money` e `tokens` são reservados. Campos extras como `command` são rejeitados nas ofertas. São aceitos apenas Safári e o item oficial de expedição. Não há execução de comandos externos.
- `quantity` aceita 1 a 36 unidades. `cost` é inteiro positivo. O limite diário por tipo conta unidades de todas as ofertas daquele tipo, na data da reserva em America/Sao_Paulo. Cada oferta ativa precisa caber no respectivo limite. Os padrões são 300 fichas por ingresso de Safári e 600 por Ingresso de Dungeon, uma unidade diária de cada. São valores iniciais ajustáveis.
- Na migração de 0.2, arquivos sem `offers` usam os custos legados e respeitam `safari: false`. Ao adicionar a lista, passe a editar os preços nela. Sem os três campos VIP e com o padrão anterior de 20, o teto básico passa a 10.000 em memória. O arquivo existente não é sobrescrito. Os grupos precisam estar em ordem de capacidade crescente ou igual.
- A oferta do **Safári** usa `SafariTickets.grant` do BigBangSafari. Para um pacote, o primeiro recibo é o do pedido, os demais são derivados do mesmo UUID e índice. Se houver confirmação parcial, a compra fica reservada até completar todas as unidades. Ocupa zero espaços.
- **Dungeon** requer `build/integrations/bigbangdungeon-1.7.4+pesca.1.jar` ou versão com a API `ExpeditionTickets.grant(ServerPlayer, UUID, int)`, mais Addons com FIELD_ITEMS ativo. Este JAR substitui a versão da Dungeon em homologação, nunca instale duas cópias. O Addons registra o item de pilha unitária. A Dungeon confere o registro, o inventário, o cursor e a instância, prepara o lote inteiro e grava recibo e imagem de inventário juntos no SQLite. Sem vagas suficientes, recusa sem débito ou drop. Cada Ingresso de Dungeon usa uma vaga. A conversão posterior na mão principal por `DungeonApi.redeemTicket` continua sujeita ao acesso ao mapa. Não há entrega direta de chave.
- `/pesca loja` exige confirmação. O preço, o tipo e a quantidade ficam congelados na reserva. Somente a confirmação de entrega baixa as fichas. Em caso incerto, escolha **Consultar entrega** para repetir o mesmo recibo, inclusive se a oferta tiver sido removida. Mantenha o provedor habilitado até conciliar pendências. A Dungeon reconcilia entregas interrompidas ao entrar. Se uma integração faltar, a oferta fica indisponível. Não restaure o banco de apenas um dos lados. O adaptador anterior de coins permanece desativado por padrão e fora do catálogo de fichas. Não há raid nesta loja.

### Capacidade por faixa

O servidor consulta os grupos herdados no contexto online do LuckPerms 5.4, como o VipRuntime do Essentials. A faixa mais alta vigente vence, sem somar planos. A expansão pessoal comprada no cesto soma as mesmas vagas para todos. Nenhuma faixa interfere em XP, preços, velocidade, sorte ou captura dupla. Na ausência do serviço, vale `capacity`. A expiração preserva o saldo e permite vender mesmo acima do limite. Se a sessão continuar elegível, renovar o plano ou liberar espaço retoma a captura.

| Faixa | Grupo | Base | Tempo com vara básica |
|---|---|---:|---:|
| Normal | Sem grupo | 10.000 | 41 h 40 min |
| Maré | `bmc_vip_mare_v1` | 12.500 | 52 h 05 min |
| Farol | `bmc_vip_farol_v1` | 15.000 | 62 h 30 min |
| Aurora | `bmc_vip_aurora_v1` | 20.000 | 83 h 20 min |

A 20 TPS, a vara básica produz 240 peixes por hora e 1.920 em oito horas conectado, sem interrupção. Com todas as compras de velocidade e quantidade, o intervalo de 7 segundos e a chance de 16% de captura extra rendem em média 597 peixes por hora. Uma parada do servidor interrompe a sessão. Reconecte e arremesse de novo. Não há captura offline.

Para migrar uma instalação antiga com quatro compras de velocidade, altere juntos `seconds` para 15, `floorSeconds` para 7 e `upgrades.speed.step` para 2. Confira os cinco intervalos de 15, 13, 11, 9 e 7 segundos. Recarregue com `/pesca recarregar`. Para voltar ao ritmo anterior, restaure os três valores (90, 30 e 5) e recarregue. Não substitua o arquivo inteiro pelo exemplo, que desativa a área.

### Persistência

- Persistência local em `<mundo>/bigbangfishing/<UUID>.json`, um escritor por mundo. Cada alteração usa uma cópia, escrita sincronizada e substituição atômica no mesmo diretório. Não compartilhar entre servidores. O custo de disco é síncrono por captura ou transação. Antes de aumentar a escala, medir latência e TPS com a carga esperada.
- O pedido é salvo antes do envio. Em falha incerta o saldo fica reservado, sem baixa, inclusive após reinício. **Consultar entrega** reenvia a operação previamente autorizada com o mesmo recibo. Pode concluir uma entrega ainda não efetuada. Nunca apagar a reserva, trocar a chave, alterar o banco de destino ou tentar compensação manual sem conciliar o histórico externo. Resposta recusada libera a reserva. A garantia depende da retenção e idempotência dos recibos nos serviços externos.

## Validação e rollback

`./gradlew --offline build runGametest` usa as dependências locais. Remova a opção offline em ambiente novo com acesso aos repositórios. Veja `build/reports/tests/test/index.html` e `build/gametest.xml`.

Veja [loja e VIP 0.3](docs/LOJA.md) e [validação anterior](docs/VALIDACAO.md) para ciclos, reinício, screenshots, variantes e limitações. Execute `./gradlew --offline runGametest` duas vezes no mesmo diretório descartável para conferir a leitura do registro salvo pelo processo anterior.

Na versão 0.3.5, o GameTest cobre o pouso na água, 800 ticks sem fisgada vanilla, o cesto cheio, a retomada, o recolhimento e a troca de vara. O teste de piloto usa dois perfis simulados para verificar a restrição por UUID.

Antes de retirar o mod, desligue a área, mantenha os provedores de pedidos pendentes até conciliar todos os recibos e restaure a ação anterior do NPC. Em manutenção autorizada, faça backup consistente do diretório do mundo, da configuração e dos históricos externos. Retire o JAR com o servidor parado. Preserve os saldos. Nunca restaure uma cópia antiga apenas da pesca após pagamentos, pois isso pode recriar o saldo já vendido.

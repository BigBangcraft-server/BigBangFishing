# Loja e cesto • validação da versão 0.3.0

[Configuração padrão](bigbangfishing.json) · [Operação e catálogo](../README.md)

## Entregas locais

| Componente | Caminho | SHA-256 |
|---|---|---|
| Fishing | `build/libs/bigbangfishing-0.3.0.jar` | `f4295ec28a91967c39cddc0d34ddeb029e0b7d7e1cb2f13f18d5fb7cd7b38cf0` |
| Dungeon com ponte | `build/integrations/bigbangdungeon-1.7.4+pesca.1.jar` | `e917c73c236cc777f94d5bb9377b285b331c8cf167f8e8d993bdc3e6d1266933` |

A Dungeon foi compilada em cópia isolada de 6793e2e com dois arquivos do checkout local, `src/main/java/com/bigbangcraft/dungeon/ExpeditionTickets.java` e `Ledger.java`. A versão de laboratório foi aplicada apenas à cópia. Alterações alheias no checkout não entraram no JAR. O primeiro ensaio de build não tinha os exemplos de catálogo exigidos por CatalogTest. Com os exemplos do mesmo commit, 78 testes da Dungeon passaram. A ponte só usa o inventário permanente e o ticket oficial com pilha máxima 1. A Dungeon registra quantidade e UUID na conta do destinatário e usa Vault.commit, incluindo a recuperação de imagem já existente. Recibos não devem ser limpos enquanto um pedido puder ser reprocessado. O Safári e os projetos VIP ficaram intactos.

## Como foi testado

1. Na raiz do Fishing, `./gradlew --offline build runGametest` executou 16 testes JUnit e o GameTest sem provedores. Confirmou que as ofertas não iniciam transação sem a API. A regressão cobre pesca AFK, vara, evolução, venda e retorno. A cópia do relatório ficou em `build/base-gametest.xml`.
2. No mesmo projeto, `./gradlew --offline -PshopLab runGametest` duas vezes iniciou dois processos de teste dedicados no diretório separado `run-shop-lab`. O primeiro prepara uma compra com resposta perdida, o segundo reconecta o mesmo perfil de teste e reconsulta. Relatórios em `build/shop-a.xml` e `build/shop-b.xml`. O cenário de loja toma o lugar de pier nesse perfil. Não executar em diretório com dados de jogadores. O perfil escreve apenas nos dados descartáveis do laboratório e não aceita termos interativamente.
3. O perfil usa os JARs de Dungeon acima, `../BigBangSafari/build/libs/bigbangsafari-0.1.2.jar` e `build/visual/big-minecraft-addons-0.8.6+pesca.1.jar`, com Cobblemon 1.8.4, Fabric 1.21.1, BigBangInstances 1.0.0 e bibliotecas declaradas em `gradle/shop-lab.gradle`. Preserve esses arquivos antes de limpar build. As dependências de teste não são empacotadas no Fishing.
4. O servidor descartável usou o comando e o menu de baú com jogador simulado, cliques duplicados e os provedores reais. A simulação de resposta perdida ocorre depois da chamada Java efetiva. A contagem de Safári foi lida em modo somente leitura no SQLite do próprio laboratório. O log do Cobblemon avisou sobre arquivos de backup ausentes nos perfis novos e o Loom avisou sobre mixins de integrações opcionais ausentes.

## Resultados

| Ação | Resultado |
|---|---|
| Recarregar por `/pesca recarregar` com perfil de teste autorizado | Teto 11.000, preços de 101 e 211 por lote, terceira oferta de 77 fichas. Tela conferida pelo slot da nova oferta |
| Comprar dois tickets com apenas uma vaga | Zero itens, sem reserva pendente, 1.000 fichas preservadas |
| Comprar dois ingressos do Safári sem nenhuma vaga | Duas entradas virtuais, saldo de 899 após reconsulta do mesmo pedido |
| Comprar dois tickets com duas vagas | Dois itens oficiais e saldo de 688 após reconsulta. Removidos os itens no laboratório, nova repetição não os recriou |
| Comprar um ticket na terceira oferta e perder a resposta | Um item no inventário, saldo de 688 e reserva de 77 fichas |
| Consultar após reiniciar | Um item no inventário, três tickets contabilizados no dia, dois ingressos virtuais e 611 fichas. Cálculo conferido por 1.000 − 101 − 211 − 77 |
| Simular expiração e retorno da faixa Aurora | Com 19.999/10.000, menu mostrou o excedente, pausou sem XP e preservou peixes. Ao voltar, 20.000/20.000. Venda após nova expiração deixou 0/10.000 |

O teste unitário também rejeitou custo fracionário, item substituto, tipo desconhecido, campo de comando, ID repetido e quantidade inválida. O suporte a grupos foi exercitado por conjuntos de nomes simulados, sem alterar planos reais. Não se conectou um cliente humano, nem se testou o celular, LuckPerms com planos reais, NPC, warp ou a área pública. O teste de reinício simulou perda de resposta seguida de encerramento normal, sem corte físico de energia. A área continua desligada até medir o deque.

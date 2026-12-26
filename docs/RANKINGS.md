# Rankings do BigMonCraft

A inspeção dos fontes locais encontrou oito candidatos. Apenas as duas primeiras linhas têm contrato v1 publicado e integração neste patch. A presença de código local não confirma serviço ativo.

| Ranking | Fonte e ponto de emissão | Recibo e risco | Janelas e histórico |
|---|---|---|---|
| Top pescador ativo | BigBangFishing, Session.advance depois de Store.pair. Um ponto por peixe, inclusive extra | Série da vara + catchCycles da conta + índice 0 ou 1. Só o primeiro ciclo manual elegível. Macro de rearremesso ainda é possível | S/M/G. Sem histórico confiável |
| Peixes raros | Mesmo ciclo, Rules.Fish.rare() individual no sorteio | Mesmo ID, métrica separada. Sorte e melhorias afetam a chance. Sem inferir raridade pelo nome ou preço | S/M/G. Sem histórico confiável |
| Coleção do píer | Chaves estáveis de Rules.fish do mesmo ciclo elegível. Uma descoberta por jogador e espécie | Persistir a primeira captura com a chave canônica e o recibo do peixe. Não recontar catálogo renomeado ou espécie repetida | S/M para primeiras descobertas no período, G para coleção desde a estreia. Cesto vendido perde informação |
| Pesquisa de campo | BigBangEssentials/common, CobblemonJobsBridge e CaptureCorrelationService.processCapture. Primeira captura selvagem por espécie | UUID do Pokémon como evidência mais unicidade por espécie e jogador. Exigir procedência positiva. As extrações de troca e spawn administrativo retornam false também em falhas. Bloquear origem incerta, presentes, criação e recaptura | S/M/G desde registro durável. DexDiscoveryService usa memória e permite clear. Não importar contagens nem tratar como Pokédex histórica |
| Insígnias conquistadas | BigBangGyms, Ledger.finish após commit com nova linha em medal. Exigir espelho, VITORIA e desafiante diferente do líder | Chave jogador e ginásio, conferir receipt de fight pela batalha. finish=true sozinho inclui outras lutas. Excluir revanche, exibição e ginásios de teste | S/M/G para novas medalhas. G histórico auditável cruzando medal.data e fight. at indica início da luta, insuficiente para datar vitória |
| Guardiões derrotados | BigBangCobbleEvents, RaidBridge.RAID_END com vitória, dano positivo, inscrição e presença. Após WorldEvents.guardianVictory e EventJournal.finish com SUCCESS, boss e winners | ID da ocorrência por vencedor com quórum. Excluir testes, cancelamento e presença sem dano. RaidDensJobsBridge de Jobs não assina o evento | S/M/G. Histórico de vencedores permite conferir G com agenda oficial e regras de contribuição comprovadas. Result não contém data final |
| Trilhas concluídas | BigBangCobbleEvents, EventJournal.Run.winners em EXPEDICAO, todas as pistas e finish persistido com SUCCESS | ID da ocorrência por vencedor. Validar rota, inscrição e janela oficial. Não pontuar só por entrar | S/M/G. Vincular ocorrência ao perfil original para auditar G. boss=false sozinho não identifica o modo. Falta data final |
| XP por habilidade | BigBangSkills, somente após beta confirmado. JdbcProgressRepository.applyDelta deve completar true após commit de xp_ledger e player_progress | event_id, UUID, skill_id, escopo e servidor. delta_xp positivo de ação autorizada e validada contra exploração. Excluir ADMIN, origem desconhecida, XP pago, AFK e integrações sem evidência. XpService.accepted sozinho não comprova gravação | S/M/G por habilidade e escopo. Validar cobertura do ledger, estornos e created_at. Exige soma decimal exata com quatro casas, fora do COUNT v1 |

## Critérios comuns

S corresponde à semana iniciada na segunda-feira, M ao mês civil e G ao geral. O núcleo também calcula temporada. Usar America/Sao_Paulo e instante original do servidor, sem reemitir por janela. Maior pontuação primeiro, depois UUID em ordem crescente conforme Store.read. UUID é interno. Exibir só nome público, posição e valor. Exigir humano online, filtrar técnicos e bots em excluded antes da ativação e validar o filtro com a equipe. Nunca usar nomes da lista visual como fonte. Não há ranking de compras, VIP ou gasto real.

A API aceita eventos recentes de até cinco minutos. Não enviar dados antigos com data atual. Qualquer importação futura deve partir de cópia somente leitura, conferir integridade e autoria pelos recibos, excluir duplicatas e contas inelegíveis, reconciliar totais por origem e repetir em base descartável sem mudar o resultado. Sem prova de data ou procedência, omitir a janela correspondente. Não foi feita importação.

## Pesca implementada

O clique principal com vara registrada no píer abre uma oportunidade de até 30 segundos. A boia precisa chegar à água e a captura precisa ser gravada. A oportunidade expira no primeiro ciclo, pausa ou cesto cheio. Comando, piloto, criativo, operador nível 2+, venda e ciclos automáticos ficam fora. A pesca normal continua igual. O limite de 30 segundos cobre os 15 segundos padrão mais o voo. Ajustes de duração acima desse limite e atrasos fortes podem deixar a fisgada fora. Verificar macros e cadência antes de premiar. A regra limita AFK contínuo, sem garantir presença humana contra automação.

FishingRanks usa reflexão em cache. Cada peixe gera fishing.catches e cada raro também fishing.rare_catches com valor 1 e dificuldade vazia. Em busy, unavailable ou conclusão excepcional, repetir em 1, 2 e 4 segundos com o mesmo recibo e instante. Não há fila durável. Falhas prolongadas, desligamento após salvar e antes do envio ou desconexão podem perder pontos. Nenhum replay do diário gera pontos. catchCycles conta ciclos, não peixes. A conta não preserva a sequência de capturas, horários, bônus ou atividade manual.

Account.value é projeção do cesto. Uma eventual métrica econômica precisaria de recibos de venda liquidada por moeda, com estornos. Não somar fichas, dinheiro do jogo, saldo, compras ou XP da vara.

## Verificação e reversão

Java 21, compilação incremental local das quatro classes do patch e dois testes FishingRanksTest com armazenamento temporário. Ensaio isolado com Engine, Settings, Store e Leaderboards locais e SQLite descartável confirmou recuperação após unavailable, duplicata e valores 2 e 1 em quatro janelas. Falta validar o clique e filtros em servidor de homologação com e sem o mod, inclusive pausas, macros e conta técnica. Para desligar, desativar ambas as métricas na configuração do núcleo e reiniciar em janela autorizada. Para remover o adaptador, reverter apenas este patch. Nenhum campo de save foi adicionado.

## Conferência de interrupções v1

A primeira falha transitória emite BMC_FISH_V1 no log privado do servidor com UUID, métrica, ID, instante original e estado pending. O esgotamento emite exhausted. Também existem expired, error e rejected após retry. Um pending pode ter sido entregue depois. Recusas imediatas por inelegibilidade e ausência intencional do mod não geram aviso. Restringir acesso aos logs e conservá-los até a conferência.

Usar tools/reconcile_fishing.py do BigBangLeaderboards com snapshot consistente do banco e logs descompactados. O relatório separa entregues de ausentes e divergentes por chave. Nunca inventar o instante nem creditar automaticamente. Não cobre queda entre salvar a captura e enviar, ou perda do próprio log. Para fechar essa janela no futuro, gravar recibo de saída junto de Store.pair e confirmar individualmente após stored/duplicate, retomando no login ou na recuperação do serviço, sem polling por tick.

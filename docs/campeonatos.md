# Campeonatos

Todas as escritas exigem `Authorization: Bearer <access_token>`, alem das
restricoes de ADMIN nas rotas administrativas. Consultas publicas continuam
abertas. Veja [regra de autenticacao](autenticacao-escrita.md).

O formato `GRUPOS` (dois grupos seguidos de mata-mata) está documentado em
[Fase de grupos](fase-de-grupos.md), incluindo corte ímpar com vaga extra por desempenho.

Adaptação das classes de campeonato do projeto `futebol-competitivo` para as
camadas desta API. O projeto de origem permanece intacto.

## Organização

- `entity`: `Campeonato`, `Fase`, `Rodada`, `Partida`, `Resultado`, `Confronto`,
  `Classificacao`, `ClassificacaoParticipante` e seus enums, com persistência JPA.
- `repository`: `CampeonatoRepository` substitui o armazenamento em memória.
- `service`: cadastro, início, geração das fases, resultados e classificação.
  As estratégias de liga completa/parcial e Swiss ficam nos serviços, em vez de
  subclasses de entidades. `ConfrontoService` reúne jogo único e ida e volta.
- `service/classificacao`: critérios de desempate adaptados para participantes.
- `dto` e `mapper`: dados de entrada/saída, sem expor entidades JPA diretamente.
- `controller`: endpoints HTTP que delegam as operações aos serviços.

Na criação e atualização, o campeonato recebe uma lista de seleções com
`jogadorId` e `equipeId`. A API sempre cria novos participantes na mesma transação
do campeonato, mesmo que a combinação já exista em outro campeonato ou cadastro.
Jogadores e equipes devem estar previamente cadastrados.
Na atualização de um campeonato ainda não iniciado, a lista também recebe novos participantes.
Trocar a seleção no campeonato não modifica o participante de outros campeonatos.

## Endpoints

| Método | Caminho | Operação |
| --- | --- | --- |
| POST | `/campeonatos` | Criar |
| GET | `/campeonatos` | Listar |
| GET | `/campeonatos/{id}` | Consultar com calendário e histórico |
| PUT | `/campeonatos/{id}` | Atualizar enquanto estiver `CRIADO` |
| DELETE | `/campeonatos/{id}` | Deletar o campeonato e sua estrutura |
| POST | `/campeonatos/{id}/iniciar` | Gerar a estrutura e iniciar |
| POST | `/campeonatos/{id}/rodadas/swiss` | Gerar a próxima rodada suíça |
| PUT | `/campeonatos/{id}/partidas/{partidaId}/resultado` | Registrar resultado |
| GET | `/campeonatos/{id}/classificacao` | Consultar a última classificação |
| GET | `/campeonatos/{id}/classificados?quantidade=2` | Consultar os primeiros colocados |

### Deletar

`DELETE /campeonatos/{id}` exclui definitivamente o campeonato em qualquer status,
incluindo fases, grupos, rodadas, partidas e classificações. Organização,
participantes, jogadores e equipes são preservados. Retorna `204 No Content`
em caso de sucesso e `404 Not Found` se o campeonato não existir.

### Criar

```json
{
  "organizacaoId": 1,
  "edicao": 2026,
  "participantes": [
    {"jogadorId": 1, "equipeId": 1},
    {"jogadorId": 2, "equipeId": 2},
    {"jogadorId": 3, "equipeId": 3},
    {"jogadorId": 4, "equipeId": 4}
  ]
}
```

Organização ativa, edição positiva e lista com no mínimo 4 participantes são obrigatórios.
O mesmo jogador não pode aparecer mais de uma vez no campeonato, mesmo com equipes diferentes.
Essa regra vale para criação e atualização. Participante, jogador e equipe precisam estar
ativos na criação, atualização e início do campeonato.

O campeonato não possui nome próprio: pertence a uma organização por `ManyToOne`.
Uma mesma organização pode ter vários campeonatos. Cadastre a organização em
`POST /organizacoes` com `{"nome":"Liga Local","ativo":true}` e use o ID retornado.
O CRUD inclui `GET /organizacoes`, `GET /organizacoes/{id}`, `PUT /organizacoes/{id}`
e `DELETE /organizacoes/{id}` (desativação lógica). A listagem e a consulta incluem
organizações inativas; `PUT` permite atualizar o nome e reativá-las. A desativação
preserva campeonatos existentes, mas impede novos vínculos e novos inícios.

### Iniciar

Ao iniciar, a lista de participantes é embaralhada antes de gerar a estrutura
de qualquer formato. A primeira rodada fica `EM_ANDAMENTO` e as demais ficam
`PENDENTE`. Novos resultados só podem ser adicionados na rodada em andamento.
Ao finalizar todas as partidas dessa rodada, a próxima rodada já gerada entra
automaticamente em andamento. No Swiss, a próxima rodada entra em andamento
quando é gerada pelo endpoint correspondente. A correção de placares já registrados
continua permitida, inclusive em rodadas finalizadas.

A ordem sorteada fica persistida no campeonato. No Swiss,
isso define a primeira rodada; as seguintes utilizam a classificação atual.

Liga completa, com no mínimo quatro participantes:

```json
{ "formato": "LIGA", "turnoEreturno": true }
```

Liga parcial: a quantidade de jogos deve ser no mínimo 3, menor que o número de
participantes e produzir um total par quando multiplicada por esse número.

```json
{ "formato": "LIGA_PARCIAL", "jogosPorParticipante": 3 }
```

Suíço: a primeira rodada é criada ao iniciar. As seguintes são geradas após o
encerramento da rodada anterior, usando a classificação. A folga fica registrada
na rodada e não concede pontos, seguindo o comportamento da origem. O serviço
prioriza confrontos inéditos. A escolha da folga
prioriza quem teve menos folgas e, entre esses, os piores colocados, tentando
outros candidatos quando necessário para viabilizar o pareamento. Somente após
esgotar as combinações sem repetição permite revanche, minimizando a quantidade
de confrontos repetidos na rodada. Toda revanche inverte o mando do último
encontro entre os participantes, inclusive quando já houve várias revanches.

```json
{ "formato": "SWISS", "totalRodadas": 3 }
```

### Eliminatório

Inicie com `POST /campeonatos/{id}/iniciar`:

```json
{ "formato": "ELIMINATORIO" }
```

São necessários no mínimo 4 participantes. Com 4, a primeira rodada representa
as semifinais e a segunda a final. Qualquer quantidade a partir de 4 é aceita.
A API sorteia os participantes e ajusta a chave à próxima potência de 2,
concedendo folgas somente na primeira etapa. Com 5, há 1 jogo preliminar e 3
avanços diretos; com 6, 2 jogos e 2 avanços; com 7, 3 jogos e 1 avanço; com 8,
4 jogos nas quartas. Folgas não geram partidas ou resultados fictícios.

O campo `confrontos` da fase contém toda a chave, inclusive os avanços diretos
(um participante e nenhuma partida) e as referências `origemUmId`/`origemDoisId`
dos confrontos seguintes. As rodadas futuras ficam pendentes e recebem suas
partidas com os vencedores ao finalizar a etapa anterior. A agenda tem exatamente
`quantidade de participantes - 1` partidas até definir o campeão.

Cada item de `fases[].rodadas` e `fases[].confrontos` expõe `etapa`, com um
`codigo` estável para integração e um `nome` para apresentação. Por exemplo:

```json
"etapa": { "codigo": "SEMIFINAL", "nome": "Semifinal" }
```

Os nomes são definidos desde a geração da chave, inclusive nos confrontos ainda
sem participantes: Fase preliminar, Trinta e dois avos de final, Dezesseis avos
de final, Oitavas de final, Quartas de final, Semifinal e Final. Para chaves ainda
maiores, usa-se "Eliminatória de N participantes". Havendo folgas, a primeira
etapa é "Fase preliminar". Com 4 participantes, as etapas são Semifinal e Final;
com 5 a 7, Fase preliminar, Semifinal e Final; com 8, Quartas de final,
Semifinal e Final. Nas ligas e no Swiss, `etapa` é `null`.

O envio individual mantém a finalização automática da rodada. O endpoint de
resultados em lote permite salvar parcialmente sem finalizar, seguido do endpoint
de finalização manual. Ao encerrar a final, o campeonato fica `FINALIZADO`.
Consulte o campeão em `GET /campeonatos/{id}/vencedor`. O eliminatório não gera
tabela de pontos; o progresso é apresentado pelo chaveamento.

Empates exigem pênaltis com placares não negativos e diferentes:

```json
{ "golsMandante": 1, "golsVisitante": 1, "penaltisMandante": 5, "penaltisVisitante": 4 }
```

No jogo único, pênaltis só são aceitos quando o placar termina empatado. Gol de
ouro não é suportado. Correções que mantêm o vencedor do confronto são permitidas.
Se uma correção muda o vencedor, o adversário na próxima etapa é atualizado
somente se esse confronto ainda não tiver resultado; caso contrário, a alteração
é rejeitada para preservar os jogos posteriores. A final pode ser corrigida,
atualizando o campeão, sem reabrir o campeonato.

#### Opções de ida e volta

No mesmo endpoint de início, use `formatoEliminatorio`:

```json
{ "formato": "ELIMINATORIO", "formatoEliminatorio": "IDA_E_VOLTA" }
```

Essa opção gera dois jogos com mandos invertidos em todos os confrontos,
inclusive a final. Para manter apenas a final em jogo único:

```json
{ "formato": "ELIMINATORIO", "formatoEliminatorio": "IDA_E_VOLTA_FINAL_UNICA" }
```

O valor `JOGO_UNICO` mantém uma partida por confronto e é o padrão quando o
campo não é enviado. `formatoEliminatorio` é específico de `ELIMINATORIO`;
`turnoEreturno` continua sendo a configuração da liga, sem substituir esse campo.
A escolha é persistida e retornada em `fases[].formatoEliminatorio`.

Cada etapa agrupa a ida e a volta de seus confrontos. Em `confrontos[]`, `tipo`
indica `IDA_E_VOLTA` ou `JOGO_UNICO`, e `partidas` lista a ida antes da volta.
Registre a ida antes da volta; o envio em lote também permite informar os dois
placares juntos, em qualquer ordem. A etapa só finaliza quando todas as suas
partidas têm resultado, respeitando a opção de finalização manual.

O vencedor é determinado pela soma dos gols, sem critério de gol fora de casa.
Empates na ida são permitidos e não admitem pênaltis. Na volta, pênaltis são
obrigatórios apenas se o agregado ficar empatado, mesmo quando o placar do jogo
de volta não é um empate. Por exemplo, ida 2 × 0 e volta 2 × 0 exigem pênaltis
na volta. Se o agregado não empatar, pênaltis são rejeitados.

Correções são verificadas pelo agregado, preservando o confronto seguinte se
ele já tiver resultado. Se corrigir ambos os placares em uma etapa ainda aberta,
envie-os juntos no lote para validar o estado final da correção. Os mandos das
duas partidas seguintes são atualizados quando há mudança de vencedor permitida.
Folgas não geram jogos fictícios. São `2 × (participantes − 1)` jogos com todas
as etapas em ida e volta, ou um jogo a menos com a final única.

A migração V6 adiciona a configuração sem alterar as versões anteriores.

#### Disputa opcional de terceiro lugar

Inclua `disputaTerceiroLugar: true` ao iniciar:

```json
{
  "formato": "ELIMINATORIO",
  "formatoEliminatorio": "IDA_E_VOLTA_FINAL_UNICA",
  "disputaTerceiroLugar": true
}
```

A opção é desabilitada por padrão. Também é aceita no início de `MISTA` e
`GRUPOS`, sendo transferida para o mata-mata gerado após a fase classificatória.
Não é aceita em campeonatos somente de liga, liga parcial ou Swiss.

O confronto usa os perdedores das duas semifinais, considerando o agregado e
os pênaltis quando aplicáveis. O modo respeita a escolha do eliminatório:

| Configuração | Terceiro lugar | Final |
| --- | --- | --- |
| `JOGO_UNICO` | Jogo único | Jogo único |
| `IDA_E_VOLTA` | Ida e volta | Ida e volta |
| `IDA_E_VOLTA_FINAL_UNICA` | Ida e volta | Jogo único |

`GET /campeonatos/{id}` expõe `fases[].disputaTerceiroLugar`. O confronto do
terceiro lugar tem `terceiroLugar: true` e `etapa.codigo: TERCEIRO_LUGAR`, com
nome "Disputa de terceiro lugar". Suas origens apontam para as semifinais e,
nesse confronto, significam seus **perdedores**. A final mantém `etapa.codigo: FINAL`.

As duas decisões compartilham a última rodada, identificada como `DISPUTAS_FINAIS`,
"Final e disputa de terceiro lugar". Os resultados podem ser registrados em
qualquer ordem, respeitando ida antes da volta de cada confronto. A rodada e o
campeonato só são finalizados depois de todas as partidas de ambas as decisões.
O envio parcial sem finalizar e a finalização manual também são suportados.

Após o campeonato finalizar, `GET /campeonatos/{id}/terceiro-lugar` retorna o
participante vencedor dessa disputa. `/vencedor` continua retornando o campeão.
Uma correção no terceiro lugar não altera o campeão. Trocar o vencedor de uma
semifinal é rejeitado se a final **ou** o terceiro lugar já tiver resultado.

A disputa acrescenta 1 partida em jogo único ou 2 em ida e volta. A migração V7
preserva campeonatos existentes com a opção desabilitada.

### Formato misto: liga e eliminatório

Inicie em `POST /campeonatos/{id}/iniciar`:

```json
{
  "formato": "MISTA",
  "turnoEreturno": false,
  "quantidadeClassificados": 4
}
```

O campeonato deve ter pelo menos 4 participantes e o corte deve estar entre 4
e o total de participantes, inclusive. `quantidadeClassificados` é obrigatório
para o formato misto. A primeira fase é uma liga completa, em turno único ou
turno e returno, usando a classificação e os critérios de desempate existentes.
A configuração fica disponível em `fases[0].quantidadeClassificados`.

Ao finalizar a última rodada da liga, a API gera automaticamente a fase
eliminatória (`ordem: 2`, `tipo: ELIMINATORIA`) com os melhores classificados.
O campeonato permanece em andamento. O envio parcial de resultados sem finalizar
continua aguardando a finalização explícita da última rodada para fazer a transição.

A chave usa o posicionamento da liga: em chaves completas, 1º contra último,
2º contra penúltimo, distribuídos para os dois primeiros só poderem se enfrentar
na final. Quando há folgas, os melhores colocados avançam diretamente na primeira
etapa. Qualquer quantidade de classificados a partir de 4 é aceita. Os nomes das
etapas e as origens dos confrontos seguem o contrato do eliminatório em jogo único.

As rodadas são numeradas dentro de cada fase; use seus IDs nos endpoints.
`GET /campeonatos/{id}` retorna as duas fases após a transição. A tabela e os
snapshots da liga são preservados durante o mata-mata; os jogos eliminatórios não
somam pontos à liga. `GET /campeonatos/{id}/classificacao` continua retornando
a classificação da liga e `/vencedor` retorna o campeão após a final eliminatória.

Uma correção de placar da liga, antes de haver resultados no mata-mata, recalcula
a classificação e atualiza os classificados e as posições na chave. Após haver
resultados eliminatórios, correções na liga são rejeitadas para preservar as
partidas posteriores. As correções do mata-mata seguem as regras do eliminatório.

A migração `V4` adiciona a configuração de classificados sem modificar os scripts
já aplicados nem apagar dados de campeonatos existentes.

Os confrontos melhor de três/cinco continuam indisponíveis.

### Registrar resultado

```json
{ "golsMandante": 2, "golsVisitante": 1 }
```

Os gols são obrigatórios e não negativos. Liga e Swiss não utilizam pênaltis ou
gol de ouro. É necessário encerrar as rodadas em ordem. O mesmo endpoint permite
corrigir placares já registrados, inclusive após o encerramento do campeonato.
Uma partida de outro campeonato retorna 404.

Uma correção recalcula a classificação da rodada afetada e de todas as rodadas
concluídas seguintes, incluindo posições e movimentação, sem duplicar jogos ou
alterar as classificações anteriores à correção. Se a rodada ainda estiver em
andamento, sua classificação só é gerada ao encerrar todas as partidas. No Swiss,
os confrontos já gerados são preservados; próximas rodadas utilizam a classificação
corrigida. Reenviar o mesmo placar não altera os dados nem refaz os sorteios de desempate.

A classificação é gerada ao concluir cada rodada, com estatísticas acumuladas:
vitória vale três pontos, empate um e derrota zero. A ordem de desempate padrão
é pontos, vitórias, saldo, gols pró e sorteio. O critério de confronto direto está
disponível como no projeto de origem, mas não integra a sequência padrão.
O sorteio usa chaves fixas durante cada ordenação para respeitar o contrato do
comparador. Cada rodada recebe registros próprios, preservando o histórico e
evitando a contagem duplicada de partidas. Ao concluir todas as rodadas, o
campeonato passa para `FINALIZADO`.

## Validação

Os testes cobrem persistência em H2, vínculos com participantes, ida e returno,
folgas, liga parcial, Swiss, classificação histórica, confrontos e validação HTTP.
Execute com JDK 25:

```powershell
.\mvnw.cmd test "-Dspring.profiles.active=test"
```

Para acompanhar campeonatos completos com agenda, resultados simulados e
classificação após cada rodada, execute apenas a classe de simulação:

```powershell
.\mvnw.cmd test "-Dtest=CampeonatoSimulacaoTests"
```

Ela cobre liga de turno único, turno e returno, liga parcial com participantes
pares e ímpares, Swiss com folgas e Swiss com revanches. Nas ligas, a agenda
completa aparece antes dos resultados; no Swiss, aparece conforme cada rodada
é gerada. As tabelas incluem pontos, jogos, vitórias, empates, derrotas, gols,
saldo e movimentação. Os placares utilizam uma semente fixa; empates totais na
classificação continuam sujeitos ao sorteio do serviço, e a agenda inicial varia
conforme o embaralhamento dos participantes. Cada cenário cria seus
próprios participantes em H2 e desfaz os dados ao terminar. As queries SQL ficam
desabilitadas apenas nesta classe para facilitar a leitura da simulação.

### Executar cada cenário por um main

Em `src/test/java/com/datadynecode/futcompetitivo/api/simulacao`, execute o método
`public static void main(String[] args)` da classe desejada na IDE, usando JDK 25
e o classpath de testes:

| Classe | Cenário |
| --- | --- |
| `liga.LigaTurnoUnicoMain` | Sete participantes, turno único |
| `liga.LigaTurnoReturnoMain` | Sete participantes, turno e returno |
| `liga.LigaParcialImparMain` | Sete participantes, quatro jogos por participante |
| `liga.LigaParcialParMain` | Seis participantes, dois jogos por participante |
| `swiss.SwissComFolgasMain` | Sete participantes, três rodadas |
| `swiss.SwissComRevanchesMain` | Quatro participantes, cinco rodadas e inversão de mando nas revanches |

Cada main inicia o Spring sem servidor HTTP, com H2 em memória exclusivo para a
execução. Reutiliza a mesma simulação e as mesmas verificações dos testes,
imprime agenda, resultados, classificações e campeão, desfaz os dados simulados
e fecha o contexto ao terminar. Não é necessário iniciar a API previamente.

Os testes estão organizados em `controller` (contratos e validação HTTP),
`service` (regras e persistência) e `simulacao` (cenários completos).
`simulacao/suporte` contém o simulador, a definição dos cenários e o executor dos
mains, compartilhados sem instanciar classes de teste. Somente o teste de
inicialização da aplicação permanece no pacote raiz.

## Resultados em lote sem finalizar a rodada

O envio individual de resultado continua finalizando automaticamente a rodada
quando todas as partidas têm placar. Como alternativa, envie um ou mais resultados
pela rota `PUT /campeonatos/{id}/rodadas/{rodadaId}/resultados`:

```json
{
  "resultados": [
    {"partidaId": 10, "resultado": {"golsMandante": 2, "golsVisitante": 1}},
    {"partidaId": 11, "resultado": {"golsMandante": 0, "golsVisitante": 0}}
  ]
}
```

Use o ID da rodada e os IDs das partidas que deseja preencher ou corrigir.
A rodada deve estar `EM_ANDAMENTO`; partidas duplicadas, de outras rodadas ou
uma lista vazia são rejeitadas. A operação é transacional. Partidas não enviadas
mantêm seus placares. É possível enviar uma única partida por vez e reenviar
placares para corrigi-los enquanto a rodada está em andamento.

As partidas ficam finalizadas, mas a rodada permanece `EM_ANDAMENTO`, sem atualizar
sua classificação, liberar a próxima rodada ou encerrar o campeonato.
Para concluir, envie `POST /campeonatos/{id}/rodadas/{rodadaId}/finalizar`, sem corpo.
Todas as partidas devem ter resultado. A finalização atualiza a classificação
e avança a próxima rodada da liga; no Swiss, a próxima continua sendo gerada
pelo endpoint próprio. Na última rodada, o campeonato é finalizado.

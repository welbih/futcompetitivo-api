# Historico de confrontos entre dois jogadores

```http
GET /jogadores/{id}/confrontos/{adversarioId}
```

Endpoint publico. Nao exige login ou role; se um Bearer for enviado, ele sera
validado como nas demais consultas publicas. A consulta aceita jogadores inativos.
`id` e `adversarioId` sao IDs de **jogadores**, nao de participantes ou equipes.
Os dois jogadores precisam existir e os IDs devem ser diferentes e positivos.

O retorno possui somente quatro campos na raiz: `jogador`, `adversario`,
`campeonatos` e `x1`. Nao existe resumo geral somando as modalidades.

## Parametros e paginacao

| Parametro | Padrao | Validacao |
| --- | --- | --- |
| `id` e `adversarioId` (caminho) | obrigatorios | IDs inteiros positivos, distintos, dentro do tipo Long |
| `paginaCampeonatos` | `0` | Inteiro a partir de zero, dentro do tipo Integer |
| `tamanhoCampeonatos` | `20` | Inteiro entre 1 e 100 |
| `paginaX1` | `0` | Inteiro a partir de zero, dentro do tipo Integer |
| `tamanhoX1` | `20` | Inteiro entre 1 e 100 |

```http
GET /jogadores/1/confrontos/2
GET /jogadores/1/confrontos/2?paginaCampeonatos=1&tamanhoCampeonatos=10&paginaX1=0&tamanhoX1=20
```

As paginas sao independentes: trocar a pagina dos campeonatos nao muda a do X1.
Cada `historico` segue os nomes de paginacao ja utilizados no projeto:

- `content`: partidas da pagina solicitada.
- `page`: numero da pagina, iniciando em zero.
- `size`: tamanho solicitado.
- `totalElements`: quantidade de partidas validas entre os dois jogadores na modalidade.
- `totalPages`: quantidade de paginas daquela modalidade; zero sem partidas.

Pagina alem da ultima retorna `200`, `content: []`, os totais reais e o resumo
completo. Nao muda automaticamente a pagina solicitada. Se uma posicao existente
ultrapassar o limite de offset Integer suportado pela consulta JPA, retorna `400`;
paginas alem do total sao respondidas vazias sem executar a busca paginada.

## Contagem e perspectiva

Cada modalidade contem `resumo`, calculado sobre **todo o historico valido
daquela modalidade**, e `historico`, que e paginado. O resumo nao e calculado
somando apenas os itens da pagina e nao utiliza partidas contra outros jogadores.

Campos do resumo:

- `totalPartidas`: partidas disputadas entre os dois jogadores na modalidade.
- `vitoriasJogador`: vitorias do jogador informado em `{id}`.
- `vitoriasAdversario`: vitorias do jogador informado em `{adversarioId}`.
- `empates`: partidas com gols iguais, inclusive com decisao nos penaltis.
- `golsJogador` e `golsAdversario`: gols de cada jogador, sem somar penaltis.

Sempre vale `totalPartidas = vitoriasJogador + vitoriasAdversario + empates`.
Inverter os IDs inverte as identificacoes, equipes, gols, penaltis e vitorias
na resposta, preservando as partidas e a contagem de empates.

Sao consideradas somente partidas:

- `FINALIZADA`, com gols dos dois lados preenchidos e nao negativos.
- Entre exatamente os dois jogadores solicitados, em qualquer mando e com
  quaisquer equipes/registros de participante utilizados.
- Vinculadas a um campeonato ou a uma serie X1. Os blocos nunca misturam modalidades.

Canceladas, agendadas, em andamento, sem resultado valido, folgas e avancos
sem partida nao entram. O status da rodada ou competicao nao precisa estar
finalizado. W.O.s registrados como partidas finalizadas com placar valido
entram seguindo a mesma regra das estatisticas atuais.

Cada jogo de ida e volta conta separadamente, sem placar agregado. Uma partida
empatada decidida nos penaltis e um empate no resumo. Inativar jogador, equipe,
participante ou organizacao nao exclui resultados. Nao ha cache de agregados:
correcoes confirmadas de placar refletem na proxima consulta.

## Dados e ordenacao do historico

As partidas de cada modalidade sao ordenadas por **`partidaId` decrescente**.
Esta e uma ordem deterministica por identificador, nao uma data ou cronologia
comprovada. A paginacao por offset pode mudar entre requisicoes se novas partidas
forem finalizadas ou resultados forem removidos/cancelados.

Cada item possui:

- `partidaId`, `origem` (`CAMPEONATO` ou `X1`), `jogador` e `adversario`.
- `jogadorMandante`: `true` quando o jogador de `{id}` foi mandante; `false`
  quando foi visitante. Os demais campos continuam normalizados pela perspectiva
  desse jogador, mesmo quando ele foi visitante.
- `equipeJogador` e `equipeAdversario`: contrato existente de equipe, incluindo
  nome, `logoUrl` (pode ser `null`) e situacao atual do cadastro.
- `golsJogador`, `golsAdversario` e `penaltis`. Os penaltis reutilizam o contrato
  das estatisticas: `null` sem disputa ou `{jogador, adversario}` com os valores
  separados do placar de gols.
- `competicao`: contrato das estatisticas, com `id`, `nome`, `organizacao` e
  `edicao`. Interprete o ID junto da origem.
- `fase`, com `tipo` e `etapa`, e `rodada`, com ID e numero, para campeonatos.
  As etapas reutilizam os codigos existentes, incluindo `PRELIMINAR`, `SEMIFINAL`,
  `FINAL` e `TERCEIRO_LUGAR` quando aplicaveis. Fases de liga/grupos tem `etapa: null`.
- `idaOuVolta`: `IDA`, `VOLTA`, `JOGO_UNICO` ou `null` fora de confronto eliminatorio.
- Em X1, `competicao.id` identifica a serie e `numeroPartida` identifica o jogo;
  `fase`, `rodada`, `organizacao`, `edicao` e `idaOuVolta` sao `null`.
- `dataPartida`: somente uma data persistida poderia preencher o campo. O modelo
  atual nao armazena data de partida, portanto retorna **`null`**. Nao usa ID,
  numero da rodada ou momento da consulta para inventar uma data.

Identificacoes e logos sao os dados atuais dos cadastros, como nas estatisticas
existentes; nao sao snapshots dos nomes usados na data da partida.

## Exemplo completo de resposta

Neste exemplo, Ana venceu uma partida de campeonato por 3x1 e empatou um X1
por 2x2, com penaltis de 4x5. A volta do confronto de campeonato ainda nao foi
finalizada, portanto nao entra no historico. IDs e nomes sao ilustrativos.

```json
{
  "jogador": {"id": 1, "nome": "Ana", "apelido": "A10"},
  "adversario": {"id": 2, "nome": "Bruno", "apelido": "B9"},
  "campeonatos": {
    "resumo": {
      "totalPartidas": 1,
      "vitoriasJogador": 1,
      "vitoriasAdversario": 0,
      "empates": 0,
      "golsJogador": 3,
      "golsAdversario": 1
    },
    "historico": {
      "content": [
        {
          "partidaId": 101,
          "origem": "CAMPEONATO",
          "jogador": {"id": 1, "nome": "Ana", "apelido": "A10"},
          "adversario": {"id": 2, "nome": "Bruno", "apelido": "B9"},
          "jogadorMandante": true,
          "equipeJogador": {"id": 10, "nome": "Azul", "logoUrl": "https://example.com/azul.png", "ativo": true},
          "equipeAdversario": {"id": 11, "nome": "Verde", "logoUrl": "https://example.com/verde.png", "ativo": true},
          "golsJogador": 3,
          "golsAdversario": 1,
          "penaltis": null,
          "competicao": {
            "id": 20,
            "nome": "Liga da Vila 2026",
            "organizacao": {"id": 3, "nome": "Liga da Vila"},
            "edicao": 2026
          },
          "fase": {"id": 30, "ordem": 2, "tipo": "ELIMINATORIA", "etapa": {"codigo": "SEMIFINAL", "nome": "Semifinal"}},
          "rodada": {"id": 40, "numero": 1},
          "idaOuVolta": "IDA",
          "numeroPartida": null,
          "dataPartida": null
        }
      ],
      "page": 0,
      "size": 20,
      "totalElements": 1,
      "totalPages": 1
    }
  },
  "x1": {
    "resumo": {
      "totalPartidas": 1,
      "vitoriasJogador": 0,
      "vitoriasAdversario": 0,
      "empates": 1,
      "golsJogador": 2,
      "golsAdversario": 2
    },
    "historico": {
      "content": [
        {
          "partidaId": 102,
          "origem": "X1",
          "jogador": {"id": 1, "nome": "Ana", "apelido": "A10"},
          "adversario": {"id": 2, "nome": "Bruno", "apelido": "B9"},
          "jogadorMandante": false,
          "equipeJogador": {"id": 10, "nome": "Azul", "logoUrl": "https://example.com/azul.png", "ativo": true},
          "equipeAdversario": {"id": 11, "nome": "Verde", "logoUrl": "https://example.com/verde.png", "ativo": true},
          "golsJogador": 2,
          "golsAdversario": 2,
          "penaltis": {"jogador": 4, "adversario": 5},
          "competicao": {"id": 8, "nome": "X1 #8", "organizacao": null, "edicao": null},
          "fase": null,
          "rodada": null,
          "idaOuVolta": null,
          "numeroPartida": 2,
          "dataPartida": null
        }
      ],
      "page": 0,
      "size": 20,
      "totalElements": 1,
      "totalPages": 1
    }
  }
}
```

Sem historico em nenhuma modalidade:

```json
{
  "jogador": {"id": 1, "nome": "Ana", "apelido": "A10"},
  "adversario": {"id": 2, "nome": "Bruno", "apelido": null},
  "campeonatos": {
    "resumo": {"totalPartidas": 0, "vitoriasJogador": 0, "vitoriasAdversario": 0, "empates": 0, "golsJogador": 0, "golsAdversario": 0},
    "historico": {"content": [], "page": 0, "size": 20, "totalElements": 0, "totalPages": 0}
  },
  "x1": {
    "resumo": {"totalPartidas": 0, "vitoriasJogador": 0, "vitoriasAdversario": 0, "empates": 0, "golsJogador": 0, "golsAdversario": 0},
    "historico": {"content": [], "page": 0, "size": 20, "totalElements": 0, "totalPages": 0}
  }
}
```

## Erros e integracao

- `400`: IDs iguais, nao positivos ou fora do tipo; paginas negativas, tamanhos
  fora de 1..100 e parametros numericos invalidos/fora do tipo.
- `404`: jogador consultado ou adversario inexistente. A mensagem identifica o
  ID ausente: `Jogador nao encontrado: <id>`. Valida o jogador de `{id}` primeiro.
- `200`: jogadores existem, mesmo sem partidas, com modalidade vazia ou pagina
  alem do total.

Regras de negocio e jogador inexistente usam `ProblemDetail`, como na API.
Exemplo da rejeicao de IDs iguais:

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "Os jogadores do confronto devem ser diferentes.",
  "instance": "/jogadores/1/confrontos/1"
}
```

O frontend deve manter os controles de pagina separados e usar `resumo` para
os totais, nunca recalcular o resumo a partir de `content`. Nao combinar os
blocos para exibir uma estatistica geral. Renderize `null` de data, apelido ou
logo como ausencia de informacao.

## Consultas e compatibilidade

A agregacao por modalidade acontece no banco e as paginas usam limite/offset.
As consultas partem de `partida` e usam relacionamentos escalares, evitando
duplicacao por fase, rodada ou confronto e evitando consultas N+1. Uma consulta
com dados nas duas modalidades usa no maximo cinco instrucoes SQL: dois jogadores,
um agregado agrupado por origem e duas paginas. Paginas vazias podem dispensar buscas.

O endpoint executa em transacao de leitura `REPEATABLE_READ`, para manter resumo
e paginas consistentes no PostgreSQL durante a mesma requisicao. Novas consultas
podem refletir alteracoes confirmadas depois desse snapshot.

Nao e necessaria migration. O endpoint de estatisticas e os demais endpoints
mantem seus contratos e regras existentes.

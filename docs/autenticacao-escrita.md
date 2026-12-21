# Autenticacao obrigatoria nas operacoes de escrita

Todas as operacoes de escrita da API de recursos exigem um usuario autenticado,
com JWT Bearer valido. A regra e centralizada em `ResourceServerConfig` e vale
tambem para endpoints novos: somente `GET`, `HEAD` e `OPTIONS` sao liberados
por padrao; os demais metodos exigem autenticacao.

```http
POST /jogadores
Authorization: Bearer <access_token>
Content-Type: application/json

{"nome":"Jogador"}
```

## Operacoes protegidas

O requisito se aplica a `POST`, `PUT`, `PATCH` e `DELETE`, incluindo:

- Cadastro/edicao de jogadores, equipes, participantes, organizacoes e campeonatos.
- Upload de trofeu, cadastro de X1, inicio de campeonatos, geracao de rodadas Swiss.
- Registro/correcao de resultados individuais ou em lote, finalizacao de rodadas
  e encerramento de X1.
- Cadastro de usuario, alteracao de senha e ativacao/inativacao de usuarios.
- Logout e todas as operacoes administrativas ja existentes.

Regras especificas de `ROLE_ADMIN` continuam tendo prioridade: exclusoes de
campeonatos/X1/organizacoes, ativacao/inativacao de jogadores e equipes, edicao
de organizacao, identificacao do campeonato, agendas/grupos/confrontos manuais,
abertura do mata-mata, desistencias e cancelamento de desistencias, entre outras.
`GET` e `HEAD /campeonatos/{id}/mata-mata/vagas` tambem exigem ADMIN.

As demais escritas exigem autenticacao sem acrescentar uma restricao de ADMIN.
Isso inclui cadastro e ativacao/inativacao de usuarios: esta alteracao protege
essas rotas com sessao, preservando as demais regras de negocio existentes.

## Status de autenticacao e autorizacao

| Situacao | Resposta |
| --- | --- |
| Escrita sem Bearer | `401 Unauthorized` |
| Token invalido, expirado, revogado ou associado a usuario inativo/inexistente | `401 Unauthorized` |
| Usuario autenticado sem ADMIN em rota administrativa | `403 Forbidden` |
| Usuario autenticado com permissao | Fluxo normal da rota: validacao, regra de negocio e persistencia |

Requisicoes rejeitadas pela seguranca nao executam a operacao do controller.
A resposta de seguranca pode ter corpo vazio e cabecalho `WWW-Authenticate`;
o frontend deve tratar `401`/`403` pelo status, sem depender de JSON no corpo.

## Login e conta inicial

O login continua no Authorization Server, que possui sua propria cadeia de
seguranca. Nao e necessario ter um JWT previo para solicitar o primeiro token:
envie as credenciais do cliente OAuth2 via HTTP Basic e as credenciais do usuario
no grant ja existente:

```http
POST /oauth2/token
Authorization: Basic <credenciais-do-cliente>
Content-Type: application/x-www-form-urlencoded

grant_type=urn:futcompetitivo:params:oauth:grant-type:password&username=<email>&password=<senha>
```

O cliente e o usuario precisam ser validos; o login nao permite criar ou editar
recursos de dominio anonimamente. O fluxo OAuth2, o formato do token e suas
validacoes permanecem os existentes.

`POST /usuarios` deixou de permitir cadastro anonimo. Para cadastrar outro
usuario, envie uma sessao valida. A conta inicial precisa estar provisionada
previamente, por exemplo pelos scripts existentes do ambiente de desenvolvimento.
`PUT /usuarios/senha` continua usando o usuario do token e exigindo a senha atual.

No frontend, mantenha as credenciais do cliente e o token nos mecanismos de
servidor ja usados pela aplicacao. Anexe o Bearer nas chamadas de escrita ao
backend; o navegador nao deve receber o segredo do cliente OAuth2.

## Consultas, SSE e CORS

As consultas publicas continuam sem sessao, inclusive classificacoes,
estatisticas, dados de campeonatos, X1 e `GET /campeonatos/{id}/eventos` (SSE).
As consultas que ja exigiam ADMIN mantem essa restricao.

`OPTIONS` continua disponivel para preflight, sujeito as origens e cabecalhos
permitidos pelo CORS. `Authorization` ja e permitido na configuracao atual;
configure `CORS_ORIGINS` com as origens reais do frontend. Um preflight nao
executa a escrita e nao dispensa o Bearer na requisicao seguinte.

Nenhum payload, formato de resultado, evento SSE ou esquema do banco mudou.
A exigencia e a mesma em todos os profiles. Nao e necessaria migration.

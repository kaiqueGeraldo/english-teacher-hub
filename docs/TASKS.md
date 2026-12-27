# Plano de execução

Auditoria profunda concluída pelo responsável com 61/61 testes em PostgreSQL 17. Ajustes finais da v1.0 aprovados em testes unitários, MVC e de componentes. Integração com V6 pendente.

JWT de 24 horas. Apenas avulsas e remarcações pontuais podem ocupar INTERVALO ou BLOQUEADO com confirmação explícita e `permitirForaDaGrade: true`. Recorrências exigem LIVRE. Nunca permitir sobreposição. Remarcação para hoje ou dia posterior, inclusive em horário já passado hoje, com destino diferente da origem.

## 1 • Entrar e organizar alunos

- Backend prepara Java 21, Spring Boot, Flyway e PostgreSQL. Criar professor único, autenticação e CRUD de alunos com controle de versão.
- Frontend conecta BFF, login, saída, navegação privada, lista, busca e formulário de aluno.
- QA configura Compose no backend com PostgreSQL, volume e healthcheck, exemplos de ambiente sem segredos, CI e massa fictícia opt-in separada das migrations de produção. Coordenador prepara raiz do monorepo, README e .gitignore.
- Aceite com banco vazio, migrations repetíveis no startup sem reaplicação, recusa anônima, senha incorreta, cookie privado, saída, criação, edição concorrente, filtros e exclusão de aluno sem vínculos.

### Verificação local em 26/12/2026

Aceite local confirmado pelo responsável pelo projeto após as verificações abaixo. Passaram os 9 testes com PostgreSQL real, Compose, login pelo BFF e CRUD de alunos.

| Execução | Resultado |
| --- | --- |
| Temurin 21.0.13.1 e `./mvnw.cmd -o package "-Dtest=DadosAlunoTest,JwtServiceTest,FatiaUmMvcTest"` | JAR gerado. Passaram 3 testes unitários e 2 de MVC com repositórios isolados. |
| `./mvnw.cmd verify` | Quatro casos com Testcontainers não conseguiram iniciar o PostgreSQL 17. A sessão recusou acesso ao motor Docker. |
| Node 24, `npm ci --offline --no-audit --no-fund` com npm 11, `npm run lint`, `npm run typecheck`, `npm test`, `npm run build` | Instalação por cache, análise estática, 8 testes e build de produção aprovados. |
| `docker compose config -q` e `docker compose up -d --build --wait` | Configuração válida. Inicialização bloqueada por falta de acesso ao Docker Desktop. |
| Playwright com Chrome e Next em produção, 1366 e 375 px | Passaram redirecionamento para login, navegação por teclado, exibição de senha, largura da tela, 401 anônimo e 403 para origem externa. Essas verificações usam o BFF real e não exigem banco. |

Na última tentativa, o Playwright acessou o Next em porta temporária na mesma sessão e recebeu HTTP 502 no login porque a API não iniciou. A porta 3000 não respondeu a partir de outra sessão. Os arquivos locais de configuração estão fora do Git.

O fluxo de CI em Linux inclui as etapas integradas. A execução do CI remoto não foi verificada.

## 2 • Montar a semana e abrir exceções

- Backend implementa grade versionada, regras, projeção e sessões. Aplicar validação transacional e proteção contra sobreposição.
- Frontend entrega navegação anterior, hoje e próxima, datas, horas e cabeçalhos fixos. Mostrar os sete dias no desktop e rolagem horizontal com coluna de horas fixa no celular. Usar cores suaves, texto e padrões para distinguir estados sem depender da cor. Aula ocupa a altura proporcional à duração, com nome e intervalo. Separar claramente “Só esta aula” de “Alterar horário fixo a partir de…”.
- QA monta semana fictícia com Lara Nogueira às quartas 19:00–20:00 e sextas 20:00–21:00, Bruno Seixas às terças 08:00–09:30, pausa e fim de semana bloqueado. Incluir uma avulsa de duas horas.
- Aceite com intervalos adjacentes, colisão parcial e total, pausa, bloqueio, dois pedidos simultâneos, regra sem fim contra aula distante e virada de ano. Remarcar entre semanas, remarcar novamente, cancelar destino e conferir que a origem não volta. Verificar que conflito deixa origem intacta. Mudar um fixo e conferir o outro dia, o passado e as exceções. Alterar disponibilidade preservando semanas anteriores.

### Verificações da Fatia 2 em 26/12/2026

- JDK 21 isolado, Maven offline. Compilados código e testes, inclusive os 10 casos de integração da Fatia 2. Passaram os 12 testes de DadosAlunoTest, JwtServiceTest, FatiaUmMvcTest e CalendarioTest.
- Auditoria estática da V1 para Agenda (2 colunas) e da V2 para Grade (4), Faixa (6), Recorrencia (8) e Sessao (8). Verificados nomes, tipos, nulabilidade, comprimentos, unicidade individual e chave composta da raiz. Conferidos os recursos GiST na documentação do PostgreSQL 17.
- Node 24 com dependências já instaladas. Lint, typecheck, 14 testes Vitest e build do Next aprovados.
- PowerShell analisado sem erro de sintaxe. O teste isolado de disponibilidade da porta 3000 sinalizou indisponibilidade quando o sandbox recusou a abertura do soquete.
- Docker e Testcontainers não executados nesta sessão por solicitação do responsável. Ficam pendentes a aplicação da V2 com Hibernate validate, os testes com PostgreSQL 17, a inicialização completa e o Playwright com API e banco reais. O cenário de navegador cobre desktop e celular em fuso diferente de São Paulo.

## 3 • Preparar, registrar e compartilhar

- Backend adiciona planejamento, registro, histórico paginado, dificuldades recentes e exportação derivada da mesma grade.
- Frontend abre o perfil pela aula com próxima aula e últimos pontos de reforço no topo. Editar plano e concluir aula no painel lateral. Adicionar ação “Copiar horários livres da semana” e confirmação acessível.
- QA testa plano transferido ao remarcar, proteção de plano ao alterar fixo, registro corrigido sem duplicar aula, inativação protegida e resumo consultável em menos de um minuto. Conferir texto sem nomes, blocos contíguos unidos, horários passados excluídos e semana sem vagas.

### Verificações da Fatia 3 em 26/12/2026

- JDK 21 isolado e Maven offline com seleção explícita de DadosAlunoTest, JwtServiceTest, FatiaUmMvcTest, CalendarioTest e AcompanhamentoTest. Passaram 15 testes unitários e MVC. Compilados também os quatro novos cenários de integração no grupo FatiaTres de FatiaDoisIntegracaoTest.
- Auditoria estática. V1 intacta. Na V2, Sessao mantém id UUID PK, aluno_id UUID FK obrigatório, data DATE, inicio e fim TIME e status VARCHAR(10) obrigatórios. recorrencia_id e remarcada_de_id são FKs UUID opcionais. Unicidade em (recorrencia_id, data) e em remarcada_de_id. A alteração da entidade só adiciona comportamento.
- Na V3, Planejamento e Registro usam sessao_id UUID como PK e FK obrigatória para sessao. Os campos TEXT obrigatórios são tema e resumo. materiais, tarefa, avancos e dificuldades aceitam null. O conjunto de categorias usa registro_categoria com sessao_id UUID FK para registro e categoria VARCHAR(13), ambos obrigatórios, PK composta e CHECK dos cinco valores. As FKs escalares são impostas pelas migrations.
- Node 24. Passaram npm run lint, npm run typecheck, npm test (21 testes), npm run build e git diff --check. CI atualizado para três migrations e a massa opt-in. O script de demonstração só insere a agenda com os exemplos se ainda não existir grade.
- Por solicitação do responsável, sem Docker ou Testcontainers nesta sessão. Pendentes aplicação da V3, Hibernate validate, consultas e transações em PostgreSQL 17, carga de demonstração, inicialização e Playwright integrado em desktop e celular. O cenário novo cobre correção, navegação e consulta do perfil. O tempo de leitura ainda precisa de validação humana.

## Polimento das fatias 1 a 3

- JDK 21 na sessão e Maven offline com seleção explícita de DadosAlunoTest, JwtServiceTest, FatiaUmMvcTest, CalendarioTest e AcompanhamentoTest. Compilação aprovada e 16 testes unitários e MVC passaram.
- Node 24. Passaram npm run lint, npm run typecheck, npm test (24 testes) e npm run build. Os novos casos de componente cobrem máscara, limite e envio do WhatsApp, lote de dias com horários distintos, conversão do último dia inclusivo, abertura de bloco livre e indicadores de aula.
- V1 a V3 preservadas. Sem alteração de entidades ou de esquema. O limite E.164 cabe em varchar(30). Os limites de planejamento e registro são aplicados sobre colunas TEXT. Contatos antigos não foram reescritos.
- Por solicitação do responsável, Docker e Testcontainers ficaram fora desta rodada. Os cenários de integração de lote, cadeia de remarcações e contadores foram compilados. Restam a verificação com PostgreSQL real, Hibernate validate, inicialização e Playwright integrado. Auditoria profunda aguarda aceite.

## Dashboard operacional, pausa assistida e refinamentos

- Início em /dashboard com resumo semanal, dez pendências mais recentes e preparação para os próximos sete dias. As consultas em lote evitam N+1. A contagem exata de pendências percorre as ocorrências históricas, mesmo com o limite de dez itens na resposta.
- Prévia e confirmação de pausa ou inativação com revisão, trava da agenda e preservação de planos. A V4 permite uma vigência vazia para encerrar versões futuras sem apagar referências. V1 a V3 intactas. CI ajustado para quatro migrations.
- Agenda com busca de horários fixos por aluno, blocos uniformes no lote, contatos e vigências estruturados no perfil, bandeiras SVG locais e toast compartilhado.
- JDK 21 isolado, Maven offline com package e seleção explícita de DadosAlunoTest, JwtServiceTest, FatiaUmMvcTest, CalendarioTest, AcompanhamentoTest e OperacionalTest. JAR gerado e 20 testes unitários e MVC aprovados. Cenários de integração de pausa e rollback compilados.
- Node 24. Passaram npm run lint, npm run typecheck, npm test (28 testes), npm run build e git diff --check.
- Por solicitação do responsável, sem Docker e Testcontainers nesta sessão. Pendentes aplicação da V4, consultas e transações em PostgreSQL real, inicialização e Playwright integrado. Auditoria profunda reservada para a próxima etapa.

## Refinamento do dashboard e seletor de semana

- Indicadores, distribuição de domingo a sábado e até cinco aulas futuras. Se faltam aulas na janela inicial, a API consulta em lote as próximas sessões e as chaves das raízes para completar a lista sem duplicar projeções.
- Seletor semanal por teclado ou mouse, contraste dos blocos livres por horário de São Paulo, perfil nos fixos e prévia de compartilhamento com consulta da semana seguinte.
- JDK 21 isolado e Maven offline com package e seleção de DadosAlunoTest, JwtServiceTest, FatiaUmMvcTest, CalendarioTest, AcompanhamentoTest e OperacionalTest. JAR gerado e 21 testes unitários e MVC aprovados.
- Node 24. Passaram lint, typecheck, 32 testes Vitest, build de produção e git diff --check. Cobertura de abertura automática do painel, virada de ano, início exato de bloco livre e cópia explícita.
- V1 a V4 intactas. Sem Docker ou Testcontainers por solicitação do responsável. Consultas novas em PostgreSQL e validação visual integrada no navegador permanecem pendentes. Auditoria profunda reservada para a etapa dedicada.

## Simplificação da disponibilidade e ajustes de UX

- A edição parte da disponibilidade atual. O POST reutiliza a versão do domingo atual e o DELETE revalida a grade anterior sob a trava da agenda. A consulta de regras e sessões é feita em lote, sem projetar semanas indefinidamente.
- Agenda com ações e navegação em duas linhas, prévia visual e mensagem editável para WhatsApp. Dashboard com listas de altura limitada e acesso à semana fora da área de rolagem.
- JDK 21 isolado na sessão. Maven offline com package e seleção explícita de DadosAlunoTest, JwtServiceTest, FatiaUmMvcTest, CalendarioTest, AcompanhamentoTest, OperacionalTest e GradeServiceTest. JAR gerado e 28 testes unitários e MVC aprovados.
- Frontend aprovado em npm run lint, npm run typecheck, npm test (35 testes) e npm run build. git diff --check sem erros.
- V1 a V4 preservadas, sem nova migration. Docker e Testcontainers não executados por solicitação do responsável. Persistência, rollback, concorrência em PostgreSQL e validação visual em navegador com API real ficam para a rodada integrada.

## Fechamento funcional da v1

Novas funcionalidades congeladas. Auditoria profunda aguarda aceite.

- Compartilhamento em texto simples e evolução de nível no perfil. Uma consulta adicional por perfil recupera todos os marcos em ordem decrescente. O volume retornado cresce com o histórico do aluno. A exclusão de um marco preserva o nível atual.
- Conferência estática da entidade EvolucaoNivel com a V5. V1 a V4 intactas. CI atualizado para cinco migrations.

| Coluna | Java | PostgreSQL | Aceita null |
| --- | --- | --- | --- |
| id | UUID gerado | UUID PK | Não |
| aluno_id | UUID | UUID FK com ON DELETE CASCADE | Não |
| nivel_anterior | Nivel como string, comprimento 2 | VARCHAR(2) | Não |
| nivel_novo | Nivel como string, comprimento 2 | VARCHAR(2) | Não |
| data_mudanca | LocalDate | DATE com padrão em America/Sao_Paulo | Não |
| observacao | String, comprimento 500 | VARCHAR(500) | Sim |
| criado_em | Instant | TIMESTAMPTZ | Não |

- JDK 21 isolado e Maven offline com package. JAR gerado e 32 testes aprovados em DadosAlunoTest, JwtServiceTest, FatiaUmMvcTest, CalendarioTest, AcompanhamentoTest, OperacionalTest, GradeServiceTest e EvolucaoNivelTest.
- Node 24. Lint, typecheck, 38 testes Vitest e build de produção aprovados.
- Cenário Testcontainers compilado em FatiaUmIntegracaoTest para registro, correção, nível inalterado, ordenação, exclusão por aluno, restrições e cascata. Docker e Testcontainers não executados por solicitação do responsável. Pendentes aplicação da V5, Hibernate validate, integração PostgreSQL, inicialização e navegador com API real.

### Correção da preparação dos testes após a V5

Na execução local do responsável, os cinco testes de FatiaUmIntegracaoTest passaram, incluindo a evolução de nível. Os 17 erros de FatiaDoisIntegracaoTest ocorreram na preparação por falta de evolucao_nivel no TRUNCATE de aluno. A limpeza agora inclui as duas tabelas explicitamente. Após a correção, Maven package com JDK 21 recompilou os testes e aprovou os 32 casos unitários e MVC. A repetição de verify com PostgreSQL real permanece pendente.

## Auditoria da v1 em 27/12/2026

- Maven offline com Temurin 21.0.13.1 selecionado na sessão e JVM de testes em UTC. `package` gerou o JAR e aprovou 36 testes em DadosAlunoTest, JwtServiceTest, FatiaUmMvcTest, CalendarioTest, AcompanhamentoTest, OperacionalTest, GradeServiceTest e EvolucaoNivelTest.
- Antes da correção, o MVC aceitou confirmação numérica em uma avulsa. A regressão cobre confirmação explícita, revisão inteira e horários estritos. A virada semanal foi verificada às 03h UTC de 03/01/2027.
- Node 24.18.0. Passaram lint, typecheck, os 50 testes Vitest e o build de produção. Foram reproduzidas e corrigidas falhas no logout sem configuração do backend e na conversão de entradas inválidas em links.
- As leituras filtram vigências e limitam o carregamento da próxima aula. O histórico usa contagem por janela e consulta de contagem separada quando uma página posterior à primeira está vazia. A contagem exata ainda depende do volume histórico. Sem cache ou alterações em V1 a V5.
- Por solicitação do responsável, Docker e Testcontainers não foram executados. Os 25 testes de integração foram compilados. Permanecem sem confirmação em PostgreSQL o rollback após falha no segundo item do lote, a concorrência, os efeitos das escritas, as consultas modificadas e a validação do esquema pelo Hibernate. Playwright integrado e medição de desempenho também ficaram pendentes.

## Fechamento da v1.0 em 27/12/2026

- O responsável confirmou 61/61 testes da auditoria anterior com PostgreSQL 17. O cenário manual 5.3 motivou a correção da primeira grade. A confirmação inicial e a carga de demonstração adotam 29/12/2019, domingo exigido pela V2. Bases existentes mantêm suas vigências. As alterações posteriores continuam limitadas ao domingo atual e aos futuros.
- A exclusão de aluno já verifica qualquer sessão ou recorrência sob a trava da agenda. O novo cenário integrado cria e registra uma avulsa na semana anterior e exige 409 na exclusão.
- Conferência estática das entidades e migrations V1 a V6. Permanecem os mapeamentos de professor, agenda e aluno (V1), grade, faixa, recorrência e oito campos originais de sessão (V2), planejamento, registro e categorias (V3), vigência de recorrência (V4) e evolução de nível (V5). A única coluna nova é sessao.motivo, String anulável com comprimento 300 em JPA e VARCHAR(300) anulável na V6. V1 a V5 intactas. CI exige seis migrations.
- O histórico paginado e a consulta recursiva em lote recuperam os motivos sem consulta por aula. A semana e o dashboard não expõem esses textos. O custo da cadeia continua proporcional ao total de origens visitadas.
- JDK 21 restrito à sessão. Maven offline com package e as oito classes unitárias e MVC da auditoria aprovou 38/38 e gerou o JAR. Compilados três novos testes de integração para retroatividade, exclusão, limite, omissão, normalização, persistência, histórico e cadeia.
- Frontend aprovado em npm run lint, npm run typecheck, npm test (57/57) e npm run build. Cobertura de conflitos, encadeamento e igualdade dos dias úteis, início da aula em São Paulo, aviso de planejamento e motivos. git diff --check sem erros.
- Por solicitação do responsável, sem Docker ou Testcontainers nesta sessão. Aplicação da V6, Hibernate validate, testes em PostgreSQL 17 e repetição do roteiro integrado no navegador continuam pendentes.

## Visibilidade no histórico do aluno

- O responsável confirmou 54/54 cenários manuais da rodada anterior. Agora o histórico e os quatro contadores incluem sessões terminais futuras. O filtro status antecede a paginação e também vale para a contagem de páginas vazias. A consulta de contadores mantém uma única agregação. V1 a V6 preservadas.
- JDK 21 isolado, Maven offline com package e as oito classes unitárias e MVC da auditoria. JAR gerado e 39/39 aprovados. Frontend aprovado em lint, typecheck, Vitest (58/58) e build. git diff --check sem erros.
- Compilado o cenário integrado de remarcação e cancelamento futuros com plano, motivos, referências, filtros, paginação e contadores. Sem Docker ou Testcontainers por solicitação do responsável. A consulta atualizada em PostgreSQL e o fluxo integrado no navegador permanecem sem execução nesta rodada.

## Verificação de entrega

Por fatia, executar Maven verify com JDK 21 e Testcontainers PostgreSQL, instalação npm pelo lockfile com Node 24, lint, typecheck, testes unitários e de componentes, build e Playwright integrado com banco descartável. Conferir desktop, celular, teclado e datas em navegador com fuso diferente de São Paulo. Validar Compose e inicialização sem dados de demonstração por padrão. Registrar falhas e limitações no relatório da entrega.

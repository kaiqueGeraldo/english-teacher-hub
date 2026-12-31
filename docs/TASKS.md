# Teacher Hub · Entregas e verificações

## Cabeçalho, suporte e correção de pagamentos · validação local

- A engrenagem reúne senha e suporte. Apenas professores com a troca obrigatória concluída recebem os contatos do servidor. Chrome em desktop e 375 px com API real validou os dois papéis, foco, troca de senha, cópia e links sem envio externo. A ausência de canais também foi testada.
- V10 mantém uma reversão por professor. Pagamentos antigos não ganham dados retroativos. Salvar a assinatura invalida a reversão. ADMIN confirma o vencimento a restaurar antes de desfazer.
- JDK 21 e PostgreSQL 17 via Testcontainers passaram em 101 testes, incluindo banco vazio, atualização V9 para V10, papéis, repetição e confirmação desatualizada. Playwright passou no cenário de cobrança em desktop e 375 px contra a API e o banco isolados, incluindo recarga após desfazer. Sem publicação.

## Alertas do backup · 31/12/2026

O Healthchecks.io monitora o cron das 06h UTC com tolerância de 30 minutos. O Gmail recebeu dois alertas DOWN e duas recuperações UP. A ausência foi simulada com prazo reduzido. A falha explícita foi testada em Docker sem credenciais do banco ou do R2, com saída 1. Após configurar o horário definitivo, a execução manual na Railway registrou `backup_ok`, download, descriptografia, leitura com pg_restore e `monitor_ok signal=success`. A próxima execução automática ainda não foi observada.

## Backup na Railway · 31/12/2026

O serviço postgres-backup-r2 foi publicado com o CLI a partir de ops/backup. Cron diário às 06h UTC, 1 vCPU, 500 MB de memória, sem volume e sem reinício automático. PostgreSQL e cron sem proxy TCP público. O workflow Backup PostgreSQL foi desativado pelo painel do GitHub após o teste, preservando CI/CD, histórico e Secrets. O YAML do backup legado mantém apenas workflow_dispatch para evitar duplicar o cron caso seja reativado.

- Docker local sem rede externa, PostgreSQL 17 descartável e armazenamento simulado. Uma restauração recriou a tabela de teste e o registro esperado. A cópia adulterada foi recusada.
- Execução manual em produção às 06h09 UTC após correção da frase de criptografia. O log confirmou 42.715 bytes enviados ao R2, leitura do objeto, integridade, descriptografia e processamento por pg_restore. Não houve importação dos dados reais em outro banco. A primeira execução pelo agendamento diário ainda não foi observada.
- [Procedimento de recuperação](../README.md#backup-diário-e-restauração). Retenção no R2, alertas e cópias dos arquivos dos alunos são independentes deste cron.

## v2.1 · Parte 2 · Implementação local

- V9 cria aluno_documento com FK composta por titular e aluno. V1–V8 preservadas. CI e integração exigem nove migrations. Upload com cotas, validação de assinatura, compensação, listagem, download privado e exclusão. Inativação preserva os arquivos. Exclusão permanente do aluno exige removê-los antes.
- Na Railway, configurar STORAGE_PROVIDER=s3, STORAGE_S3_ENDPOINT, STORAGE_S3_BUCKET, STORAGE_S3_ACCESS_KEY, STORAGE_S3_SECRET_KEY e STORAGE_S3_REGION=auto antes do deploy. Usar bucket privado dedicado. O [README](../README.md#documentos-do-aluno-na-v21) descreve cotas, armazenamento local e backup.
- BFF com repasse de multipart e stream de download. Perfil com abas e modal de documento. Listagem administrativa responsiva com ação rápida Assinatura e menu por conta. Mantidos filtros e indicadores.

### Verificações da Parte 2

- JDK 21 isolado na sessão, Maven package offline após baixar o SDK, seleção `-Dtest=*Test,!*IntegracaoTest`. JAR gerado, 60 testes unitários e MVC aprovados. Conferidos no JAR a V9 e os módulos s3 e url-connection-client, sem apache-client ou netty-nio-client.
- Node 24.18.0, npm run lint, npm run typecheck, npm test (97 testes em 10 arquivos) e npm run build aprovados. Git diff --check limpo.
- Em 31/12/2026, Maven verify com JDK 21 isolado e Testcontainers PostgreSQL 17.11 aprovou os 101 testes, incluindo 41 de integração, sem falhas ou casos ignorados. Flyway aplicou V1–V9 em banco vazio e V9 sobre V8 com dados legados. Hibernate validate passou. Cobertos ciclo de documentos, inativação, bloqueio de exclusão, isolamento entre professores e recusa de ADMIN.
- Compose isolado com storage local, API real, PostgreSQL e Next em modo produção. Playwright com Chrome aprovou 8/8 em 1366×800 e 8/8 em 375×812 com toque emulado. Cada dimensão iniciou com banco novo. Cobertos primeiro acesso, agendas, gestão de contas e cobrança, professor e aluno, upload de PNG, bytes e CSP da visualização, exclusão confirmada, histórico e concorrência de edição.
- Verificação adicional pela API do Playwright via BFF com dados sintéticos. HTML disfarçado de PDF retornou 400. Download de 4.194.304 bytes idêntico ao envio e rejeição de 4.194.305 bytes com 413. Dois uploads simultâneos para a décima vaga retornaram 201 e 409, com total de dez documentos e soma de bytes correta. Após a exclusão, cota zerada e nenhum arquivo residual. Removidos os containers e volumes descartáveis.
- R2 real e CI remota não executados. Sem commit ou publicação.

## Versão publicada

A [v2.0.0](https://github.com/kaiqueGeraldo/english-teacher-hub/releases/tag/v2.0.0) foi a primeira versão em produção, no commit [`f6f849a`](https://github.com/kaiqueGeraldo/english-teacher-hub/commit/f6f849a237c992752531853d6c1571c691ece5d6). A tag `v1.0.0` preserva a versão de professor único. Veja a [comparação entre as tags](https://github.com/kaiqueGeraldo/english-teacher-hub/compare/v1.0.0...v2.0.0).

| Etapa | Entrega e evidência |
| --- | --- |
| Rodada 1 · API e persistência | V7 migrou as contas para UUID e introduziu os papéis ADMIN e PROFESSOR. Agenda, consultas e restrições por professor. Testes de acesso cruzado, concorrência e reinicialização com PostgreSQL 17. |
| Rodada 2 · Interface e BFF | Painel administrativo, criação e desativação de contas, troca e redefinição de senha, navegação por papel e confirmação da primeira grade. Verificações locais com API, PostgreSQL e Chrome. |
| Rodada 3 · Produção | Dockerfile, healthcheck, PostgreSQL 17 privado, Next.js e BFF na Vercel, CI seletiva e deploy pelo ambiente `Production`. Publicação automática pelo Git dos provedores desativada. |
| Identidade visual | Favicon, login responsivo e ilustração multilíngue. Foram aprovados 87 testes do frontend, lint, tipos e build. Login verificado em seis dimensões de tela. |

### Evidências do fechamento

- [Execução #4](https://github.com/kaiqueGeraldo/english-teacher-hub/actions/runs/52191388688) — as CIs passaram. A ausência de `RAILWAY_TOKEN` interrompeu o deploy da API e bloqueou a Vercel. Os dois jobs de publicação passaram a referenciar o ambiente `Production`.
- [Execução #5](https://github.com/kaiqueGeraldo/english-teacher-hub/actions/runs/52193249341) — a mudança restrita a workflow e README executou apenas a detecção de escopo.
- [Execução #6](https://github.com/kaiqueGeraldo/english-teacher-hub/actions/runs/52195883610) — os cinco jobs passaram, com confirmação da Railway antes da Vercel. O responsável confirmou login, troca da senha inicial e acesso ao painel ADMIN.
- [Execução #7](https://github.com/kaiqueGeraldo/english-teacher-hub/actions/runs/52208867740) — após remover `PROFESSOR_EMAIL` e `PROFESSOR_PASSWORD` da Railway, a CI e a publicação da API passaram. Os jobs do frontend foram ignorados. A API respondeu 200 em `/health` e 401 em `/auth/me` sem token. O painel redirecionou visitantes para o login e abriu com a sessão ADMIN existente. Não houve novo login com senha nessa verificação.

## Próxima entrega

### v2.1 · Parte 1 em desenvolvimento

- Encerramento pelo drawer e por Horários fixos. Ambos usam EditorAgenda, confirmação e POST via BFF com revisão e efetivaEm. AgendaController valida Corte e delega ao serviço sob trava do professor. O fim no modelo é ateExclusivo. A entidade, a validação e o JPQL já aceitavam null. O serviço recusava qualquer raiz ocupante futura, inclusive AGENDADA sem plano (ESTADO_INVALIDO). O corte agora valida todas as raízes da regra antes de cancelar as agendadas sem plano. Uma realizada continua bloqueando. PLANO_PENDENTE orienta a remarcar ou cancelar explicitamente a aula indicada. A revisão antiga continua exigindo atualização. Sem reprodução do incidente em produção, não foi possível atribuí-lo a um desses estados.
- Disponibilidade inicia com sincronização desligada. Ao ligar, replica as faixas do dia útil em edição. Desligar mantém as faixas e libera edição independente. Finais de semana ficam separados.
- V8 substitui aluno_contato, acrescenta responsável e cobrança manual. Alunos antigos continuam adultos. Professores existentes começam em PADRAO com R$ 0,00 até revisão pelo ADMIN. Novos professores recebem o valor sugerido. O MRR soma mensalidades de professores ativos não isentos, inclusive em atraso. Último pagamento e próxima data ficam na conta.
- Backup diário criptografado e cópia opcional para R2. Consulte o [procedimento de recuperação](../README.md#backup-diário-e-restauração).

#### Verificações locais

JDK 21 restrito à sessão. Maven compilou aplicação e testes de integração e aprovou 50 testes unitários e MVC. Com Node 24, passaram npm run lint, npm run typecheck, npm test (93 testes em 10 arquivos) e npm run build. git diff --check sem erros. YAML de CI e backup lido com js-yaml, blocos de shell do backup e recuperação verificados com bash -n, ida e volta OpenSSL sobre amostra fictícia em memória.

Sem Docker por solicitação. Pendentes Testcontainers, Flyway de banco vazio e V7 para V8, validação Hibernate contra PostgreSQL 17, concorrência e navegador integrado. Não houve acesso a produção, execução do Actions, envio ao R2 ou restauração real. Não houve commit ou publicação.

#### Ajustes após homologação da Parte 1

- Ao encerrar o fixo a partir da aula selecionada, a data inicial da série também é válida. O encerramento usa o limite exclusivo já aceito desde a V4. Hoje, uma aula iniciada fica preservada. Alterar o horário mantém o mínimo anterior.
- Reprodução do falso conflito de 04/01/2027 às 07h30. Após corte em 05/01 e cancelamento pontual, a semana descontava a exceção, mas a verificação de sobreposição e o perfil usavam a vigência nominal. Agora o calendário procura a primeira ocorrência que ainda ocupa o período. A correção abrange registros existentes. O histórico conserva cancelamentos e remarcações.
- A listagem e o perfil consultam as exceções em lote, por professor e opcionalmente aluno. Conflitos e impacto de grade reutilizam as sessões carregadas. Para cada regra, o cálculo avança uma semana por exceção consecutiva, sem janela fixa nem consulta por ocorrência.
- Cadastro exibe responsável imediatamente após a opção de menor e agrupa a orientação com os contatos próprios. O editor permite até cinco faixas por dia, sem truncar grades antigas. Adicionar faixa preenche uma lacuna ou divide a faixa mais longa. Adicionar intervalo divide um bloco livre em três e cria uma pausa ajustável de 30 minutos. A sincronização de dias úteis inclui ambas as operações.
- Maven com JDK 21 aprovou 53 testes unitários e MVC. No frontend passaram lint, typecheck, 94 testes Vitest e build de produção. git diff --check sem erros. Testcontainers compilado com os cenários de corte na primeira ocorrência e reaproveitamento após cancelamento. Sem Docker, PostgreSQL real, navegador integrado ou commit nesta rodada.

#### Revisão integrada de 30/12/2026

- Limite de cinco faixas por dia no editor e no Spring, incluindo intervalos e bloqueios. A API respondeu 422 para seis faixas de um dia e conservou a revisão. Grades antigas não são truncadas e exigem adequação ao editar.
- Maven verify com JDK 21 e Testcontainers PostgreSQL 17.11 passou em 94 testes, incluindo 40 de integração. Criação em banco vazio, migração legada com passagem por V7 e V8, isolamento, concorrência, rollback e Hibernate validate. No Compose descartável, confirmação da sequência V1–V8, recriação da API e duas aplicações da massa fictícia, com 14 alunos, três recorrências e quatro sessões do professor de demonstração.
- Node 24, lint, typecheck, 95 testes Vitest, build de produção do Next em cópia isolada e git diff --check aprovados.
- Chrome headless via Playwright, Next de produção em 3317 e API real em 18317. Desktop 1366×800 e celular emulado 375×812, fuso Europe/Lisbon. Passaram 16 cenários em execuções separadas, sendo dois de bootstrap com bancos distintos, dez de alunos e quatro de contas. O primeiro ensaio de assinatura travou no seletor por rótulo do plano. A seleção por função e nome acessível passou nos dois projetos.
- Em cada dispositivo, edição de assinatura, pagamento, criação de menor sem contato próprio, perfil e cinco faixas sincronizadas com duas pausas. Para 04/01/2027 das 07h30 às 08h30, encerramento em 05/01, cancelamento da aula de 04/01, perfil sem fixos e histórico preservado. Nova série no mesmo horário, encerramento na primeira ocorrência e nova reserva após liberação. Após recarregar, uma única série ativa por agenda, também conferida no PostgreSQL.
- Ensaio local de recuperação com pg_dump 17, OpenSSL e pg_restore em outro banco vazio. Igualdade dos bytes antes e após a criptografia seguida de descriptografia e conferência das contagens de migrations, contas, agendas, grades e faixas. Não foram exercitados agendamento, secrets, Artifact, R2 ou rede da Railway. Sem acesso à produção ou commit.

#### Critérios para publicação

1. Registre o problema, os critérios de aceite e os papéis afetados. Combine mudanças de [arquitetura](ARCHITECTURE.md) e contrato antes de alterar os módulos.
2. Cubra as regras alteradas. Em mudanças de autorização ou agenda, teste dois professores, acesso indevido, concorrência no mesmo horário e revisão obsoleta. Em mudanças de esquema, teste a migração desde a base publicada e a criação de banco vazio.
3. Siga os [comandos de validação](../README.md#testes-e-build). A integração automática executa `alunos.spec.ts`. Para alterações de contas ou primeira grade, execute também `contas.spec.ts` ou `bootstrap.spec.ts` conforme o fluxo, em bancos de teste isolados. Não use produção para cargas fictícias.
4. Registre os testes executados, as limitações e os resultados. Quando houver publicação, confira os jobs selecionados, a prontidão da API e o fluxo alterado. Vincule a release ao commit validado e anote a execução correspondente.

## Histórico de implementação

Os registros abaixo descrevem o estado observado em cada etapa. Pendências, contagens e instruções antigas pertencem àquela etapa. Para operar a versão publicada, consulte o [README](../README.md) e o [guia do projeto](../AGENTS.md).

### 1 • Entrar e organizar alunos

- Backend prepara Java 21, Spring Boot, Flyway e PostgreSQL. Criar professor único, autenticação e CRUD de alunos com controle de versão.
- Frontend conecta BFF, login, saída, navegação privada, lista, busca e formulário de aluno.
- QA configura Compose no backend com PostgreSQL, volume e healthcheck, exemplos de ambiente sem segredos, CI e massa fictícia opt-in separada das migrations de produção. Coordenador prepara raiz do monorepo, README e .gitignore.
- Aceite com banco vazio, migrations repetíveis no startup sem reaplicação, recusa anônima, senha incorreta, cookie privado, saída, criação, edição concorrente, filtros e exclusão de aluno sem vínculos.

#### Verificação local em 26/12/2026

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

### 2 • Montar a semana e abrir exceções

- Backend implementa grade versionada, regras, projeção e sessões. Aplicar validação transacional e proteção contra sobreposição.
- Frontend entrega navegação anterior, hoje e próxima, datas, horas e cabeçalhos fixos. Mostrar os sete dias no desktop e rolagem horizontal com coluna de horas fixa no celular. Usar cores suaves, texto e padrões para distinguir estados sem depender da cor. Aula ocupa a altura proporcional à duração, com nome e intervalo. Separar claramente “Só esta aula” de “Alterar horário fixo a partir de…”.
- QA monta semana fictícia com Lara Nogueira às quartas 19:00–20:00 e sextas 20:00–21:00, Bruno Seixas às terças 08:00–09:30, pausa e fim de semana bloqueado. Incluir uma avulsa de duas horas.
- Aceite com intervalos adjacentes, colisão parcial e total, pausa, bloqueio, dois pedidos simultâneos, regra sem fim contra aula distante e virada de ano. Remarcar entre semanas, remarcar novamente, cancelar destino e conferir que a origem não volta. Verificar que conflito deixa origem intacta. Mudar um fixo e conferir o outro dia, o passado e as exceções. Alterar disponibilidade preservando semanas anteriores.

#### Verificações da Fatia 2 em 26/12/2026

- JDK 21 isolado, Maven offline. Compilados código e testes, inclusive os 10 casos de integração da Fatia 2. Passaram os 12 testes de DadosAlunoTest, JwtServiceTest, FatiaUmMvcTest e CalendarioTest.
- Auditoria estática da V1 para Agenda (2 colunas) e da V2 para Grade (4), Faixa (6), Recorrencia (8) e Sessao (8). Verificados nomes, tipos, nulabilidade, comprimentos, unicidade individual e chave composta da raiz. Conferidos os recursos GiST na documentação do PostgreSQL 17.
- Node 24 com dependências já instaladas. Lint, typecheck, 14 testes Vitest e build do Next aprovados.
- PowerShell analisado sem erro de sintaxe. O teste isolado de disponibilidade da porta 3000 sinalizou indisponibilidade quando o sandbox recusou a abertura do soquete.
- Docker e Testcontainers não executados nesta sessão por solicitação do responsável. Ficam pendentes a aplicação da V2 com Hibernate validate, os testes com PostgreSQL 17, a inicialização completa e o Playwright com API e banco reais. O cenário de navegador cobre desktop e celular em fuso diferente de São Paulo.

### 3 • Preparar, registrar e compartilhar

- Backend adiciona planejamento, registro, histórico paginado, dificuldades recentes e exportação derivada da mesma grade.
- Frontend abre o perfil pela aula com próxima aula e últimos pontos de reforço no topo. Editar plano e concluir aula no painel lateral. Adicionar ação “Copiar horários livres da semana” e confirmação acessível.
- QA testa plano transferido ao remarcar, proteção de plano ao alterar fixo, registro corrigido sem duplicar aula, inativação protegida e resumo consultável em menos de um minuto. Conferir texto sem nomes, blocos contíguos unidos, horários passados excluídos e semana sem vagas.

#### Verificações da Fatia 3 em 26/12/2026

- JDK 21 isolado e Maven offline com seleção explícita de DadosAlunoTest, JwtServiceTest, FatiaUmMvcTest, CalendarioTest e AcompanhamentoTest. Passaram 15 testes unitários e MVC. Compilados também os quatro novos cenários de integração no grupo FatiaTres de FatiaDoisIntegracaoTest.
- Auditoria estática. V1 intacta. Na V2, Sessao mantém id UUID PK, aluno_id UUID FK obrigatório, data DATE, inicio e fim TIME e status VARCHAR(10) obrigatórios. recorrencia_id e remarcada_de_id são FKs UUID opcionais. Unicidade em (recorrencia_id, data) e em remarcada_de_id. A alteração da entidade só adiciona comportamento.
- Na V3, Planejamento e Registro usam sessao_id UUID como PK e FK obrigatória para sessao. Os campos TEXT obrigatórios são tema e resumo. materiais, tarefa, avancos e dificuldades aceitam null. O conjunto de categorias usa registro_categoria com sessao_id UUID FK para registro e categoria VARCHAR(13), ambos obrigatórios, PK composta e CHECK dos cinco valores. As FKs escalares são impostas pelas migrations.
- Node 24. Passaram npm run lint, npm run typecheck, npm test (21 testes), npm run build e git diff --check. CI atualizado para três migrations e a massa opt-in. O script de demonstração só insere a agenda com os exemplos se ainda não existir grade.
- Por solicitação do responsável, sem Docker ou Testcontainers nesta sessão. Pendentes aplicação da V3, Hibernate validate, consultas e transações em PostgreSQL 17, carga de demonstração, inicialização e Playwright integrado em desktop e celular. O cenário novo cobre correção, navegação e consulta do perfil. O tempo de leitura ainda precisa de validação humana.

### Polimento das fatias 1 a 3

- JDK 21 na sessão e Maven offline com seleção explícita de DadosAlunoTest, JwtServiceTest, FatiaUmMvcTest, CalendarioTest e AcompanhamentoTest. Compilação aprovada e 16 testes unitários e MVC passaram.
- Node 24. Passaram npm run lint, npm run typecheck, npm test (24 testes) e npm run build. Os novos casos de componente cobrem máscara, limite e envio do WhatsApp, lote de dias com horários distintos, conversão do último dia inclusivo, abertura de bloco livre e indicadores de aula.
- V1 a V3 preservadas. Sem alteração de entidades ou de esquema. O limite E.164 cabe em varchar(30). Os limites de planejamento e registro são aplicados sobre colunas TEXT. Contatos antigos não foram reescritos.
- Por solicitação do responsável, Docker e Testcontainers ficaram fora desta rodada. Os cenários de integração de lote, cadeia de remarcações e contadores foram compilados. Restam a verificação com PostgreSQL real, Hibernate validate, inicialização e Playwright integrado. Auditoria profunda aguarda aceite.

### Dashboard operacional, pausa assistida e refinamentos

- Início em /dashboard com resumo semanal, dez pendências mais recentes e preparação para os próximos sete dias. As consultas em lote evitam N+1. A contagem exata de pendências percorre as ocorrências históricas, mesmo com o limite de dez itens na resposta.
- Prévia e confirmação de pausa ou inativação com revisão, trava da agenda e preservação de planos. A V4 permite uma vigência vazia para encerrar versões futuras sem apagar referências. V1 a V3 intactas. CI ajustado para quatro migrations.
- Agenda com busca de horários fixos por aluno, blocos uniformes no lote, contatos e vigências estruturados no perfil, bandeiras SVG locais e toast compartilhado.
- JDK 21 isolado, Maven offline com package e seleção explícita de DadosAlunoTest, JwtServiceTest, FatiaUmMvcTest, CalendarioTest, AcompanhamentoTest e OperacionalTest. JAR gerado e 20 testes unitários e MVC aprovados. Cenários de integração de pausa e rollback compilados.
- Node 24. Passaram npm run lint, npm run typecheck, npm test (28 testes), npm run build e git diff --check.
- Por solicitação do responsável, sem Docker e Testcontainers nesta sessão. Pendentes aplicação da V4, consultas e transações em PostgreSQL real, inicialização e Playwright integrado. Auditoria profunda reservada para a próxima etapa.

### Refinamento do dashboard e seletor de semana

- Indicadores, distribuição de domingo a sábado e até cinco aulas futuras. Se faltam aulas na janela inicial, a API consulta em lote as próximas sessões e as chaves das raízes para completar a lista sem duplicar projeções.
- Seletor semanal por teclado ou mouse, contraste dos blocos livres por horário de São Paulo, perfil nos fixos e prévia de compartilhamento com consulta da semana seguinte.
- JDK 21 isolado e Maven offline com package e seleção de DadosAlunoTest, JwtServiceTest, FatiaUmMvcTest, CalendarioTest, AcompanhamentoTest e OperacionalTest. JAR gerado e 21 testes unitários e MVC aprovados.
- Node 24. Passaram lint, typecheck, 32 testes Vitest, build de produção e git diff --check. Cobertura de abertura automática do painel, virada de ano, início exato de bloco livre e cópia explícita.
- V1 a V4 intactas. Sem Docker ou Testcontainers por solicitação do responsável. Consultas novas em PostgreSQL e validação visual integrada no navegador permanecem pendentes. Auditoria profunda reservada para a etapa dedicada.

### Simplificação da disponibilidade e ajustes de UX

- A edição parte da disponibilidade atual. O POST reutiliza a versão do domingo atual e o DELETE revalida a grade anterior sob a trava da agenda. A consulta de regras e sessões é feita em lote, sem projetar semanas indefinidamente.
- Agenda com ações e navegação em duas linhas, prévia visual e mensagem editável para WhatsApp. Dashboard com listas de altura limitada e acesso à semana fora da área de rolagem.
- JDK 21 isolado na sessão. Maven offline com package e seleção explícita de DadosAlunoTest, JwtServiceTest, FatiaUmMvcTest, CalendarioTest, AcompanhamentoTest, OperacionalTest e GradeServiceTest. JAR gerado e 28 testes unitários e MVC aprovados.
- Frontend aprovado em npm run lint, npm run typecheck, npm test (35 testes) e npm run build. git diff --check sem erros.
- V1 a V4 preservadas, sem nova migration. Docker e Testcontainers não executados por solicitação do responsável. Persistência, rollback, concorrência em PostgreSQL e validação visual em navegador com API real ficam para a rodada integrada.

### Fechamento funcional da v1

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

#### Correção da preparação dos testes após a V5

Na execução local do responsável, os cinco testes de FatiaUmIntegracaoTest passaram, incluindo a evolução de nível. Os 17 erros de FatiaDoisIntegracaoTest ocorreram na preparação por falta de evolucao_nivel no TRUNCATE de aluno. A limpeza agora inclui as duas tabelas explicitamente. Após a correção, Maven package com JDK 21 recompilou os testes e aprovou os 32 casos unitários e MVC. A repetição de verify com PostgreSQL real permanece pendente.

### Auditoria da v1 em 27/12/2026

- Maven offline com Temurin 21.0.13.1 selecionado na sessão e JVM de testes em UTC. `package` gerou o JAR e aprovou 36 testes em DadosAlunoTest, JwtServiceTest, FatiaUmMvcTest, CalendarioTest, AcompanhamentoTest, OperacionalTest, GradeServiceTest e EvolucaoNivelTest.
- Antes da correção, o MVC aceitou confirmação numérica em uma avulsa. A regressão cobre confirmação explícita, revisão inteira e horários estritos. A virada semanal foi verificada às 03h UTC de 03/01/2027.
- Node 24.18.0. Passaram lint, typecheck, os 50 testes Vitest e o build de produção. Foram reproduzidas e corrigidas falhas no logout sem configuração do backend e na conversão de entradas inválidas em links.
- As leituras filtram vigências e limitam o carregamento da próxima aula. O histórico usa contagem por janela e consulta de contagem separada quando uma página posterior à primeira está vazia. A contagem exata ainda depende do volume histórico. Sem cache ou alterações em V1 a V5.
- Por solicitação do responsável, Docker e Testcontainers não foram executados. Os 25 testes de integração foram compilados. Permanecem sem confirmação em PostgreSQL o rollback após falha no segundo item do lote, a concorrência, os efeitos das escritas, as consultas modificadas e a validação do esquema pelo Hibernate. Playwright integrado e medição de desempenho também ficaram pendentes.

### Fechamento da v1.0 em 27/12/2026

- O responsável confirmou 61/61 testes da auditoria anterior com PostgreSQL 17. O cenário manual 5.3 motivou a correção da primeira grade. A confirmação inicial e a carga de demonstração adotam 29/12/2019, domingo exigido pela V2. Bases existentes mantêm suas vigências. As alterações posteriores continuam limitadas ao domingo atual e aos futuros.
- A exclusão de aluno já verifica qualquer sessão ou recorrência sob a trava da agenda. O novo cenário integrado cria e registra uma avulsa na semana anterior e exige 409 na exclusão.
- Conferência estática das entidades e migrations V1 a V6. Permanecem os mapeamentos de professor, agenda e aluno (V1), grade, faixa, recorrência e oito campos originais de sessão (V2), planejamento, registro e categorias (V3), vigência de recorrência (V4) e evolução de nível (V5). A única coluna nova é sessao.motivo, String anulável com comprimento 300 em JPA e VARCHAR(300) anulável na V6. V1 a V5 intactas. CI exige seis migrations.
- O histórico paginado e a consulta recursiva em lote recuperam os motivos sem consulta por aula. A semana e o dashboard não expõem esses textos. O custo da cadeia continua proporcional ao total de origens visitadas.
- JDK 21 restrito à sessão. Maven offline com package e as oito classes unitárias e MVC da auditoria aprovou 38/38 e gerou o JAR. Compilados três novos testes de integração para retroatividade, exclusão, limite, omissão, normalização, persistência, histórico e cadeia.
- Frontend aprovado em npm run lint, npm run typecheck, npm test (57/57) e npm run build. Cobertura de conflitos, encadeamento e igualdade dos dias úteis, início da aula em São Paulo, aviso de planejamento e motivos. git diff --check sem erros.
- Por solicitação do responsável, sem Docker ou Testcontainers nesta sessão. Aplicação da V6, Hibernate validate, testes em PostgreSQL 17 e repetição do roteiro integrado no navegador continuam pendentes.

### Visibilidade no histórico do aluno

- O responsável confirmou 54/54 cenários manuais da rodada anterior. Agora o histórico e os quatro contadores incluem sessões terminais futuras. O filtro status antecede a paginação e também vale para a contagem de páginas vazias. A consulta de contadores mantém uma única agregação. V1 a V6 preservadas.
- JDK 21 isolado, Maven offline com package e as oito classes unitárias e MVC da auditoria. JAR gerado e 39/39 aprovados. Frontend aprovado em lint, typecheck, Vitest (58/58) e build. git diff --check sem erros.
- Compilado o cenário integrado de remarcação e cancelamento futuros com plano, motivos, referências, filtros, paginação e contadores. Sem Docker ou Testcontainers por solicitação do responsável. A consulta atualizada em PostgreSQL e o fluxo integrado no navegador permanecem sem execução nesta rodada.

### v2.0 • Rodada 2 • Frontend e BFF

- Teacher Hub usa a identidade de /auth/me no proxy do Next e no cabeçalho. A troca obrigatória tem prioridade sobre o papel. O painel administrativo filtra localmente a lista agregada, com custo linear por busca e sem consultas individuais por professor. Mantidos os cinco códigos de dificuldade da V3 e a escala CEFR.
- Node 24.18.0. Aprovados npm run lint, npm run typecheck, npm test (84/84 em nove arquivos), npm run build e git diff --check. Vitest cobre permissões, sessão, origem das mutações, troca de senha, filtros, confirmação de status, criação, redefinição e cópia de acesso.
- Chrome via Playwright com Next em produção, 375 e 1366 px. Verificados redirecionamento anônimo de /admin/usuarios, /alterar-senha, /dashboard e /alunos/abc, título, largura e exibição de senha no login.
- Sem Docker, alterações de backend, migrations ou dependências. Os fluxos autenticados foram testados em Vitest com respostas simuladas. Validação integrada com API e PostgreSQL reais e inspeção visual do painel autenticado em 375 px permanecem pendentes.

### v2.0 • Validação autenticada local

- Next já atendia na porta 3000. Executado `./iniciar.ps1 -SomenteBackend` com API recompilada e PostgreSQL 17.11 no volume existente, Flyway V7. Ambos saudáveis ao final.
- Playwright em Chrome, 1366×800 e 375×812 com toque. Passaram os dois cenários de `tests/e2e/contas.spec.ts` com BFF, API e banco reais. Cobertos os dois papéis, bloqueios de página e HTTP, senha temporária e voluntária, saída, login com nova senha, agenda, cadastro e contagem de aluno, redefinição durante sessão aberta, desativação, remoção do cookie e reativação. Conferida largura nas telas e nos modais. A escrita na área de transferência foi interceptada para preservar o conteúdo local.
- O primeiro ensaio confirmou a rejeição de aluno sem contato. Após incluir e-mail fictício, 2/2 passaram. As seis contas de teste foram desativadas e dois alunos fictícios permanecem vinculados a contas inativas. O administrador original continua ativo. Lint, typecheck e git diff --check aprovados.
- Para repetir apenas em ambiente local de testes, forneça ao processo Playwright as credenciais de ADMIN nas variáveis PROFESSOR_EMAIL e PROFESSOR_PASSWORD, defina HUB_E2E_CONTAS=1 e PLAYWRIGHT_CHANNEL=chrome e execute `npm run test:e2e -- contas.spec.ts`. Cada execução cria contas fictícias que permanecem inativas. Produção não acessada.

### v2.0 • Primeiro acesso do ADMIN e isolamento de agendas

- Apenas a inserção inicial do ADMIN exige troca de senha. Sem migration nova ou alteração de V1–V7. O teste de reexecução do provisionamento compara hashes, papéis, estados, pendências e datas de atualização das contas existentes.
- JDK 21 na sessão, Maven offline verify e PostgreSQL 17 via Testcontainers. Passaram 79/79, incluindo acesso cruzado a alunos, evolução, histórico, grades, recorrências, sessões, planejamento, registro, dashboard, exportação de vagas e concorrência no mesmo horário.
- Playwright com Chrome, Next de produção local, API real e bancos PostgreSQL 17 temporários. Passaram 2/2 cenários de bootstrap e personalização independente de grades em 1366×800 e 375×812. Para repetir, use um banco vazio por projeto, APP_ORIGIN=http://localhost:3317, PROFESSOR_EMAIL=bootstrap@example.invalid e o mesmo segredo temporário em PROFESSOR_PASSWORD na API e HUB_BOOTSTRAP_TESTE no Playwright. Execute bootstrap.spec.ts uma vez por projeto.
- A carga de demonstração foi aplicada duas vezes em banco descartável. A suíte alunos.spec.ts passou 10/10 com credenciais próprias do docente. CI ajustado para separar as credenciais. Workflow remoto não executado.
- Lint, typecheck e git diff --check aprovados. No ambiente habitual, somente leitura agregada. Quatro grades de quatro titulares distintos, revisão zero e nenhum vínculo divergente entre aluno e sessão ou recorrência. Sem alteração das contas locais.

### v2.0 • Configuração inicial de disponibilidade

- Esta rodada substitui a criação automática da grade de 15 faixas. Novos docentes recebem agenda vazia. Início e Agenda oferecem a sugestão ou o editor personalizado. A confirmação usa POST /grades com revisão e a mesma proteção de concorrência da edição. Cancelar descarta o rascunho. Nenhuma migration alterada ou adicionada.
- JDK 21, Maven verify offline com PostgreSQL 17 real via Testcontainers, 79/79 aprovados. Verificados agenda sem vagas, recusa de avulsa sem grade, primeira confirmação, conflito de revisão, isolamento e preservação da base. Lint, typecheck, build, Vitest (85/85) e git diff --check aprovados.
- Playwright em Chrome com Next de produção, API e PostgreSQL 17 temporários em 1366×800 e 375×812. bootstrap.spec.ts passou 2/2 com confirmação da sugestão, cancelamento sem escrita, personalização, persistência e retorno ao dashboard. alunos.spec.ts passou 10/10 com a grade de demonstração já existente, iniciando em revisão zero. A suíte contas.spec.ts foi adaptada à confirmação e não foi repetida nesta rodada.
- API local atualizada com iniciar.ps1 -SomenteBackend. API e banco saudáveis. Antes e depois da atualização, quatro grades de quatro titulares e 60 faixas no volume habitual. Nenhuma conta local foi usada para as mutações dos testes.

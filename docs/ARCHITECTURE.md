# Teacher Hub · Arquitetura da v2.1

O Teacher Hub é um monólito Spring Boot com PostgreSQL e uma aplicação Next.js. O professor é a unidade de isolamento. Cada agenda tem sua própria revisão e trava de escrita. A leitura de uma semana projeta aulas sob demanda, sem jobs ou gravações no banco.

## Componentes e limites

| Componente | Responsabilidade |
| --- | --- |
| Navegador | Renderiza a interface em pt-BR e envia requisições para `/api` na mesma origem. Mantém datas e horas civis separadas. |
| Next.js 16, React 19 e TypeScript estrito na Vercel | O [proxy](../english-teacher-hub-frontend/src/proxy.ts) consulta a identidade para a navegação. O [BFF](../english-teacher-hub-frontend/src/app/api/%5B...path%5D/route.ts) permite combinações explícitas de rota e método, valida `APP_ORIGIN` nas mutações e encaminha o JWT ao Spring via Bearer. |
| Java 21 e Spring Boot 4 na Railway | Spring Security valida o token e a conta. Controllers validam DTOs, serviços controlam transações e regras, repositórios restringem o acesso aos dados. A API aplica a autorização inclusive em chamadas diretas. |
| PostgreSQL 17 na Railway | Banco privado com volume persistente. Flyway aplica [V1–V9](../english-teacher-hub-backend/src/main/resources/db/migration/) e Hibernate valida o esquema. A extensão `btree_gist` permite combinar a identidade do professor e o intervalo na exclusão de sessões. |

O BFF usa `API_BASE_URL` no servidor, sem cache e com limite de 12 segundos na chamada à API (30 segundos para documentos). A sessão permanece no cookie HttpOnly. O [contrato](API_CONTRACT.md) detalha o JSON de cada camada, os erros e a navegação por papel.

## Execução e produção

No Windows, [iniciar.ps1](../iniciar.ps1) coordena Docker Desktop, Compose e Next. O PostgreSQL local usa `postgres:17-alpine` na porta 5433 do host e 5432 na rede interna. O Next atende em 3000 e a API em 8080. O [Dockerfile](../english-teacher-hub-backend/Dockerfile) compila com JDK 21 e executa o JAR sem privilégios no JRE 21.

Em produção, a Railway fornece `PORT`. O [healthcheck](../english-teacher-hub-backend/railway.toml) aguarda até 180 segundos por `GET /health`. A resposta indica a prontidão do Spring após a inicialização. O endpoint não consulta o banco a cada chamada.

O [GitHub Actions](../.github/workflows/ci.yml) seleciona os módulos por caminho ou por escolha manual. Pull requests executam CI. Somente a `main` publica pelo ambiente `Production`. A [integração](../.github/integracao.sh) roda uma vez quando há módulos selecionados. Com ambos no escopo, as duas CIs precisam passar antes da API e o deploy da API precisa confirmar sucesso antes da Vercel. Um job ignorado só é aceito fora do escopo.

A fila compartilhada reduz o paralelismo para evitar publicações simultâneas. Uma falha da Vercel mantém a nova API ativa. Preserve compatibilidade com a interface anterior durante a transição. Consulte o [procedimento de publicação](../README.md#primeiro-deploy) para variáveis, secrets e primeiro acesso.

## Reversão de pagamento na V10

Na mesma transação e sob a trava da conta, cada registro guarda na linha do professor o vencimento e o instante do pagamento anteriores e gera um UUID para a reversão. A comparação desse UUID evita que uma confirmação antiga desfaça um pagamento mais recente. A listagem projeta o identificador e o vencimento sem consultas adicionais. O armazenamento é constante por professor e limita a reversão ao último lançamento.

## Documentos na V9

A FK composta (professor_id, aluno_id) impede vínculos entre titulares. A API guarda metadados via JDBC na mesma transação Spring usada pela trava JPA. A consulta de cota agrega em O(n) os n documentos do professor. A listagem usa o índice por titular, aluno e data, sem chamadas ao storage por item. O BFF transmite o multipart e a resposta binária. O navegador não recebe a chave do objeto.

O upload verifica extensão, MIME, assinatura e cota antes de gravar em armazenamento privado. O serviço revalida posse e cota sob a trava da agenda após a transferência, sem avançar a revisão. Falha na transação dispara exclusão compensatória. Na exclusão, a linha é removida na transação antes do objeto e falhas do storage provocam rollback. Não há transação distribuída. Interrupções, falha de compensação ou falha de commit após excluir o objeto podem exigir reconciliação entre banco e bucket. A verificação de assinatura não examina todo o conteúdo do arquivo.

## Mudanças da V8

O aluno mantém o responsável na mesma linha e sob a mesma versão. O CHECK aluno_contato exige o contato correto de acordo com menor_de_idade. A alteração exige validar os alunos existentes sob a trava de DDL. Planeje a aplicação considerando o tamanho da tabela. A exportação de vagas continua projetando apenas horários.

A conta armazena plano, valor mensal, vencimento, instante do último pagamento e observação. A consulta administrativa agrupa alunos em uma consulta. O filtro e o resumo percorrem a lista completa no navegador em O(n) para n contas. Se a base crescer, pagine no servidor com agregação global separada. A escrita trava a conta individual. Pagamentos distintos sem data explícita avançam um mês cada, mesmo em sequência. Não há histórico contábil nem suspensão automática.

O corte usa a chave única (recorrencia_id, data) da V2 com filtro adicional por professor_id e busca os planos em lote. O custo em memória cresce com as raízes ocupantes da própria série no período. O backup é externo à aplicação e usa o ambiente Production do Actions.

## DER lógico

```mermaid
erDiagram
    PROFESSOR ||--o| AGENDA : possui
    AGENDA ||--o{ ALUNO : atende
    AGENDA ||--o{ GRADE : configura
    GRADE ||--o{ FAIXA : define
    ALUNO ||--o{ ALUNO_DOCUMENTO : possui
    ALUNO ||--o{ RECORRENCIA : possui
    ALUNO ||--o{ EVOLUCAO_NIVEL : registra
    ALUNO ||--o{ SESSAO : participa
    RECORRENCIA o|--o{ SESSAO : origina
    RECORRENCIA o|--o| RECORRENCIA : substitui
    SESSAO o|--o| SESSAO : remarca
    SESSAO ||--o| PLANEJAMENTO : prepara
    SESSAO ||--o| REGISTRO : documenta
```

A tabela professor representa contas dos dois papéis. Só PROFESSOR possui agenda. A data seleciona a versão da grade aplicável a uma sessão.

| Tabela | Chaves e campos principais |
| --- | --- |
| professor | PK UUID, email único por lower(email), senha_hash, nome, papel, ativo, precisa_trocar_senha, criado_em, atualizado_em, plano, valor_mensal, proximo_vencimento, ultimo_pagamento_em, observacao_cobranca |
| agenda | PK professor_id, revisao crescente por professor |
| grade | PK UUID, FK professor_id, vigente_desde única por professor, inicio, fim. Vale até o próximo início de vigência |
| faixa | PK UUID, FK grade_id, dia_semana, inicio, fim, tipo. Uma grade contém várias faixas disjuntas em cada dia |
| aluno | PK UUID, FK professor_id, nome, whatsapp, email, nivel, objetivo, cor, status, observacoes, observacoes_combinado, versao, menor_de_idade, responsavel_nome, responsavel_parentesco, responsavel_whatsapp, responsavel_email |
| evolucao_nivel | PK UUID, FK aluno_id com exclusão em cascata, nivel_anterior, nivel_novo, data_mudanca, observacao opcional, criado_em |
| recorrencia | PK UUID, professor_id, FK aluno_id, dia_semana, inicio, fim, desde, ate_exclusivo opcional, FK anterior_id única opcional para a versão substituída |
| sessao | PK UUID, professor_id, FK aluno_id, data, inicio, fim, status, motivo opcional (300 caracteres), FK recorrencia_id opcional, FK remarcada_de_id única opcional para a sessão anterior |
| planejamento | PK e FK sessao_id, tema, materiais como texto com links, tarefa |
| registro | PK e FK sessao_id, resumo, avancos, dificuldades |
| registro_categoria | PK (sessao_id, categoria), FK para registro e CHECK de valores permitidos |

Um aluno possui várias regras e sessões. Cada regra possui zero ou mais sessões materializadas. Uma sessão aceita no máximo um planejamento e um registro. A sessão raiz da regra tem unicidade por (recorrencia_id, data) em **todos** os estados. Uma avulsa não tem regra. O destino de remarcação tem apenas a referência à sessão anterior e mantém o mesmo aluno. Proibir ciclos por criação de destino sempre novo. FKs restritivas evitam apagar histórico. Desde a V7, os índices de busca de sessões e recorrências começam por professor_id.

## Cálculo da semana

- Usar LocalDate e LocalTime, DATE e TIME sem fuso, precisão de minutos, limites :00 ou :30, início menor que fim no mesmo dia. Intervalos [início, fim) admitem aulas consecutivas. Relógio de negócio em America/Sao_Paulo. No navegador manter datas civis sem conversão UTC.
- A semana vai de domingo a sábado. Não há grade automática. A interface sugere 07:00–21:00 de segunda a sexta com pausa 11:00–12:30 e finais de semana bloqueados. Lacunas são bloqueadas. Versões da grade começam no domingo, preservando semanas passadas. A primeira confirmação grava a base de 29/12/2019. Grades existentes, inclusive as de 01/01/2020 com revisão zero, permanecem válidas.
- Para cada data, carregar a grade vigente e regras válidas cujo dia coincida. Projetar uma AGENDADA por (regra, data) somente se a raiz persistida não existir. Somar sessões persistidas da semana, inclusive destinos vindos de semanas diferentes. CANCELADA e REMARCADA suprimem a projeção, liberam o bloco e continuam no histórico. AGENDADA e REALIZADA ocupam tempo. O passado sem registro permanece AGENDADA pendente de confirmação.
- Ao planejar, registrar, cancelar ou remarcar, materializar a raiz na transação se necessário. Remarcar valida o destino antes de gravar, marca a origem REMARCADA e cria uma AGENDADA ligada à anterior. Transferir o plano para o destino. Repetir o processo em novas mudanças. Cancelar o destino mantém a origem suprimida. Uma falha desfaz toda a operação.
- Alterar o fixo a partir de D encerra a versão anterior em D exclusivo e inicia outra em D inclusivo. A primeira ocorrência respeita o novo dia. Na v2.1, encerrar corta a vigência e cancela raízes AGENDADA já materializadas sem plano no trecho removido. Não atingir outras regras do aluno. Alterações exigem D futura e posterior ao início. Encerramentos aceitam D igual ao início, inclusive hoje se a aula ainda não começou em São Paulo. Preservar sucessoras e aulas já iniciadas. Exceções datadas continuam na regra original e destinos independentes ficam reservados. Se houver plano agendado na raiz afetada, exigir remarcação ou cancelamento explícito antes de cortar. Bloquear corte sobre realizada. Se nova regra recriar uma data já cancelada ou remarcada nessa linhagem, rejeitar e informar as datas para escolher outro início. Nenhum plano é apagado silenciosamente.
- Alterar disponibilidade cria ou atualiza a versão do domingo atual ou agenda uma versão futura e valida toda a vigência afetada. Rejeitar redução que esconda uma aula ou torne uma reserva inválida. Para exportar, reunir blocos livres adjacentes por data, excluir horários iniciados e omitir qualquer dado de aluno.

## Integridade e concorrência

Cada escrita da agenda trava a linha agenda para atualização, verifica revisão, recarrega os dados, valida e incrementa a revisão no mesmo commit. Também usar a trava nas mudanças de aluno que afetam a agenda. Leituras compostas usam um snapshot consistente. Escritas do mesmo professor aguardam a liberação da trava. Professores diferentes podem gravar em paralelo. Uma exclusão GiST por professor e intervalo local de data e hora para sessões ocupantes impede dupla reserva física. Ela não cobre projeções.

- Sessão pontual exige cobertura livre integral (salvo a exceção da decisão 2) e ausência de interseção com sessões e projeções, excluindo só a própria origem em uma mudança. Sobreposição existe quando cada início antecede o fim do outro.
- Para regras sem fim, comparar dia e horários com todas as regras de vigência comum, verificando se existe o dia na interseção. Descontar raízes canceladas e remarcadas da série antiga na interseção. Reservar a próxima semana efetivamente ocupada, se houver. Perfil, listagem de fixos e validação da grade usam a mesma regra. Validar também cada versão da disponibilidade alcançada e todas as sessões datadas ocupantes no período. Nenhuma janela arbitrária de semanas. Para sessão avulsa, uma exceção libera o horário efetivamente cancelado.
- Ao criar uma grade, inverter a verificação contra regras e sessões já existentes. Alterações em lote são atômicas. Uma aba com revisão antiga deve recarregar antes de repetir a ação.

## Decisões aprovadas

1. Projetar sob demanda reduz escrita e dispensa jobs. O histórico deve combinar projeções passadas e sessões persistidas.
2. Apenas avulsas e remarcações pontuais podem ocupar INTERVALO ou BLOQUEADO com confirmação explícita e `permitirForaDaGrade: true`. Recorrências exigem LIVRE. Nunca permitir sobreposição. Remarcação para hoje ou dia posterior, inclusive em horário já passado hoje, com destino diferente da origem. Alterações da grade a partir do domingo atual. A exclusão exige versão anterior e revalida todo o período afetado. Alterações de horário fixo a partir de data futura. Encerramento permitido desde a primeira aula ainda não iniciada. O professor confirma a sugestão ou personaliza a grade antes de agendar.
3. Pausar ou inativar com vínculos exige prévia e confirmação com revisão sob a trava da agenda. Cancelar sessões agendadas futuras e cortar regras hoje, preservando ocorrências já iniciadas hoje com corte amanhã. A V4 permite fim igual ao início apenas para representar vigência vazia, preservando referências a versões futuras encerradas. A criação continua exigindo ao menos uma ocorrência. Permitir excluir aluno somente sem vínculos. Preservar o restante via inativação.
4. Cookie HttpOnly, SameSite=Lax e Secure em produção, origem verificada em mutações, JWT de 24 horas sem renovação automática. A saída limpa o cookie, e um token já emitido expira no prazo. Cada requisição autenticada verifica conta ativa e papel por PK.

## Migração e isolamento na v2

V7 converte o singleton legado em PROFESSOR com UUID e conserva revisão, grade, alunos e histórico. Em banco novo descarta a agenda vazia. Se uma carga SQL antiga deixou dados sem conta, a V7 os associa à conta inativa legado@example.invalid. O ADMIN precisa redefinir sua senha e ativá-la para permitir login. No primeiro boot sem ADMIN configure PROFESSOR_EMAIL e PROFESSOR_PASSWORD para um administrador com e-mail diferente do legado. A inserção do primeiro ADMIN define precisa_trocar_senha=true. Até concluir a troca, a conta pode consultar a própria identidade, alterar a senha ou sair. O bootstrap não promove contas, não sobrescreve senhas e preserva a situação das contas existentes. Em produção, as duas variáveis de bootstrap foram removidas após a troca da senha. Tokens numéricos da v1 exigem novo login.

A FK composta da agenda exige papel PROFESSOR. Grade, aluno, recorrência e sessão referenciam a conta e a agenda. FKs compostas protegem aluno, versões, raízes e remarcações. Faixa, evolução, planejamento, registro e categorias herdam a posse pela FK do pai. Consultas JPA e SQL nativo usam a identidade do contexto de segurança. A exclusão GiST considera professor e intervalo. O bloqueio da agenda protege também projeções. Ao criar um PROFESSOR, o serviço insere conta e agenda vazia numa transação. A sugestão de 15 faixas existe apenas na interface até a confirmação. O dashboard consulta a grade vigente sem carregar as faixas. ADMIN não recebe agenda.

A listagem administrativa agrega alunos sem carregar seus dados. Mudanças de status serializam a verificação dos administradores ativos. A consulta por PK a cada requisição custa uma leitura e permite bloquear imediatamente contas inativas. Logout continua sem lista de revogação. A reativação pode restaurar acesso de tokens ainda válidos.

### Conferência estática JPA e Flyway

| Entidade | Mapeamento conferido |
| --- | --- |
| Professor | id UUID, nome VARCHAR(120), email VARCHAR(254), senha_hash VARCHAR(60), papel VARCHAR(15), ativo e precisa_trocar_senha BOOLEAN, criado_em e atualizado_em TIMESTAMPTZ. Todos obrigatórios |
| Agenda | professor_id UUID PK, revisao BIGINT. O banco gera papel para a FK composta |
| Aluno | id e professor_id UUID, nome VARCHAR(150), whatsapp VARCHAR(30) e email VARCHAR(254) opcionais, nivel VARCHAR(2), objetivo VARCHAR(1000), cor VARCHAR(7), status VARCHAR(10), observacoes e observacoes_combinado VARCHAR(5000) opcionais, versao BIGINT |
| Grade | id e professor_id UUID, vigente_desde DATE, inicio e fim TIME |
| Recorrencia | id, professor_id e aluno_id UUID, dia_semana INTEGER, inicio e fim TIME, desde DATE, ate_exclusivo DATE e anterior_id UUID opcionais |
| Sessao | id, professor_id e aluno_id UUID, data DATE, inicio e fim TIME, status VARCHAR(10), recorrencia_id e remarcada_de_id UUID opcionais, motivo VARCHAR(300) opcional |

O campo professor_id das quatro entidades de domínio é obrigatório, herdado de DoProfessor e imutável. O teste offline inicializa os metadados. A CI também inicializa a aplicação com PostgreSQL 17 real e verifica a sequência de versões em flyway_schema_history.

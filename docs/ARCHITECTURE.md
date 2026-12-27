# Arquitetura • v2.0, backend

Monólito Spring Boot com banco PostgreSQL e um painel Next.js. O navegador fala apenas com o BFF da própria origem. Cada professor serializa apenas as próprias escritas. Leituras projetam semanas sem jobs e sem alterar o banco.

## Inspeção técnica da referência

| Evidência em controle-financeiro | Reaproveitar | Omitir ou adaptar |
| --- | --- | --- |
| Backend, pom.xml e src/main/java | Java 21, Maven Wrapper e Enforcer, Spring Boot 4.0.2, MVC, Validation, JPA, controller, service, domain por assunto com DTOs e repositórios, infra para erros e segurança | Domínio financeiro, importação POI, cache, ShedLock, e-mail, onboarding |
| Backend, src/main/resources, pom e Compose | Flyway em db/migration, validação dos nomes, clean desabilitado, Hibernate ddl-auto validate, postgres:17-alpine, volume e Testcontainers | Schema novo desde V1, sem migrações legadas ou pgAdmin obrigatório |
| Backend, infra/security e AuthController, frontend, src/app/api/[...path] | Spring Security stateless, BCrypt, JWT HS256 via java-jwt 4.4.0, filtro Bearer, BFF converte cookie em Authorization | Login, identidade, gestão de contas e troca de senha. Sem registro público ou recuperação por e-mail |
| Frontend, package.json, tsconfig e src | Next 16.1.6 App Router, React 19.2.3, TypeScript 5 strict, alias @/* para src, Tailwind 4, screens, components, services, hooks, types e validators conforme necessidade | Dashboard operacional sem gráficos ou bibliotecas de precisão monetária |
| .github/workflows/ci.yml e scripts | GitHub Actions com Java 21 e Node 24, caches Maven/npm, lint, tipos, testes, build e E2E | Simplificar para Linux, sem probes remotos, scripts proprietários de orquestração e matriz Windows |
| .gitignore | Ausente na raiz consultada. Consolidar regras dos módulos para target, .next, node_modules, segredos e IDE, preservando .env.example | Nenhuma cópia de artefatos locais |

Na Fatia 1, por decisão aprovada, o Compose e os testes usam `postgres:17-alpine`. Na v1.0.0, o Dockerfile compila com Maven Wrapper sobre `eclipse-temurin:21-jdk` e executa o JAR sem privilégios sobre `eclipse-temurin:21-jre`. A Railway injeta `PORT` e consulta `GET /health` após o provisionamento. O script `iniciar.ps1` coordena o Docker Desktop e o Compose. A API usa a porta 8080, o PostgreSQL usa 5433 no host e 5432 internamente. As demais versões seguem a referência. Antes da publicação, revisar correções compatíveis de segurança e registrar qualquer divergência. Redis e comunicação externa ficam fora.

## DER lógico

```mermaid
erDiagram
    PROFESSOR ||--o| AGENDA : possui
    AGENDA ||--o{ ALUNO : atende
    AGENDA ||--o{ GRADE : configura
    GRADE ||--o{ FAIXA : define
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
| professor | PK UUID, email único por lower(email), senha_hash, nome, papel, ativo, precisa_trocar_senha, criado_em, atualizado_em |
| agenda | PK professor_id, revisao crescente por professor |
| grade | PK UUID, vigente_desde única por professor, inicio, fim. Vale até o próximo início de vigência |
| faixa | PK UUID, FK grade_id, dia_semana, inicio, fim, tipo. Uma grade contém várias faixas disjuntas em cada dia |
| aluno | PK UUID, nome, whatsapp, email, nivel, objetivo, cor, status, observacoes, observacoes_combinado, versao |
| evolucao_nivel | PK UUID, FK aluno_id com exclusão em cascata, nivel_anterior, nivel_novo, data_mudanca, observacao opcional, criado_em |
| recorrencia | PK UUID, FK aluno_id, dia_semana, inicio, fim, desde, ate_exclusivo opcional, FK anterior_id única opcional para a versão substituída |
| sessao | PK UUID, FK aluno_id, data, inicio, fim, status, motivo opcional (300 caracteres), FK recorrencia_id opcional, FK remarcada_de_id única opcional para a sessão anterior |
| planejamento | PK e FK sessao_id, tema, materiais como texto com links, tarefa |
| registro | PK e FK sessao_id, resumo, avancos, dificuldades |
| registro_categoria | PK (sessao_id, categoria), FK para registro e CHECK de valores permitidos |

Um aluno possui várias regras e sessões. Cada regra possui zero ou mais sessões materializadas. Uma sessão aceita no máximo um planejamento e um registro. A sessão raiz da regra tem unicidade por (recorrencia_id, data) em **todos** os estados. Uma avulsa não tem regra. O destino de remarcação tem apenas a referência à sessão anterior e mantém o mesmo aluno. Proibir ciclos por criação de destino sempre novo. FKs restritivas evitam apagar histórico. Indexar sessões por data e por (aluno_id, data), regras por dia e vigência.

## Cálculo da semana

- Usar LocalDate e LocalTime, DATE e TIME sem fuso, precisão de minutos, limites :00 ou :30, início menor que fim no mesmo dia. Intervalos [início, fim) admitem aulas consecutivas. Relógio de negócio em America/Sao_Paulo. No navegador manter datas civis sem conversão UTC.
- Domingo a sábado, grade inicial 07:00–21:00. Proposta inicial editável de segunda a sexta com pausa 11:00–12:30 e finais de semana bloqueados. Lacunas são bloqueadas. Versões da grade começam no domingo, preservando semanas passadas. A primeira confirmação grava a base de 29/12/2019. Grades existentes, inclusive as de 01/01/2020 com revisão zero, permanecem válidas.
- Para cada data, carregar a grade vigente e regras válidas cujo dia coincida. Projetar uma AGENDADA por (regra, data) somente se a raiz persistida não existir. Somar sessões persistidas da semana, inclusive destinos vindos de semanas diferentes. CANCELADA e REMARCADA suprimem a projeção, liberam o bloco e continuam no histórico. AGENDADA e REALIZADA ocupam tempo. O passado sem registro permanece AGENDADA pendente de confirmação.
- Ao planejar, registrar, cancelar ou remarcar, materializar a raiz na transação se necessário. Remarcar valida o destino antes de gravar, marca a origem REMARCADA e cria uma AGENDADA ligada à anterior. Transferir o plano para o destino. Repetir o processo em novas mudanças. Cancelar o destino mantém a origem suprimida. Uma falha desfaz toda a operação.
- Alterar o fixo a partir de D encerra a versão anterior em D exclusivo e inicia outra em D inclusivo. A primeira ocorrência respeita o novo dia. Encerrar só corta a vigência. Não atingir outras regras do aluno. D deve ser futura e posterior ao início da versão vigente, sem reescrever sucessoras. Exceções datadas continuam na regra original e destinos independentes ficam reservados. Se houver plano agendado na raiz afetada, exigir remarcação ou cancelamento explícito antes de cortar. Bloquear corte sobre realizada. Se nova regra recriar uma data já cancelada ou remarcada nessa linhagem, rejeitar e informar as datas para escolher outro início. Nenhum plano é apagado silenciosamente.
- Alterar disponibilidade cria ou atualiza a versão do domingo atual ou agenda uma versão futura e valida toda a vigência afetada. Rejeitar redução que esconda uma aula ou torne uma reserva inválida. Para exportar, reunir blocos livres adjacentes por data, excluir horários iniciados e omitir qualquer dado de aluno.

## Integridade e concorrência

Cada escrita da agenda trava a linha agenda para atualização, verifica revisão, recarrega os dados, valida e incrementa a revisão no mesmo commit. Também usar a trava nas mudanças de aluno que afetam a agenda. Leituras compostas usam um snapshot consistente. O custo é uma escrita por vez, aceitável para um professor. Uma exclusão GiST por intervalo local de data e hora para sessões ocupantes impede dupla reserva física. Ela não cobre projeções.

- Sessão pontual exige cobertura livre integral (salvo a exceção da decisão 2) e ausência de interseção com sessões e projeções, excluindo só a própria origem em uma mudança. Sobreposição existe quando cada início antecede o fim do outro.
- Para regras sem fim, comparar dia e horários com todas as regras de vigência comum, verificando se existe o dia na interseção. Reservar o horário fixo mesmo com exceções isoladas. Validar também cada versão da disponibilidade alcançada e todas as sessões datadas ocupantes no período. Nenhuma janela arbitrária de semanas. Para sessão avulsa, uma exceção libera o horário efetivamente cancelado.
- Ao criar uma grade, inverter a verificação contra regras e sessões já existentes. Alterações em lote são atômicas. Uma aba com revisão antiga deve recarregar antes de repetir a ação.

## Decisões aprovadas

1. Projetar sob demanda reduz escrita e dispensa jobs. O histórico deve combinar projeções passadas e sessões persistidas.
2. Apenas avulsas e remarcações pontuais podem ocupar INTERVALO ou BLOQUEADO com confirmação explícita e `permitirForaDaGrade: true`. Recorrências exigem LIVRE. Nunca permitir sobreposição. Remarcação para hoje ou dia posterior, inclusive em horário já passado hoje, com destino diferente da origem. Alterações da grade a partir do domingo atual. A exclusão exige versão anterior e revalida todo o período afetado. Alterações de horário fixo a partir de data futura. O professor confirma a sugestão ou personaliza a grade antes de agendar.
3. Pausar ou inativar com vínculos exige prévia e confirmação com revisão sob a trava da agenda. Cancelar sessões agendadas futuras e cortar regras hoje, preservando ocorrências já iniciadas hoje com corte amanhã. A V4 permite fim igual ao início apenas para representar vigência vazia, preservando referências a versões futuras encerradas. A criação continua exigindo ao menos uma ocorrência. Permitir excluir aluno somente sem vínculos. Preservar o restante via inativação.
4. Cookie HttpOnly, SameSite=Lax e Secure em produção, origem verificada em mutações, JWT de 24 horas sem renovação automática. A saída limpa o cookie, e um token já emitido expira no prazo. Cada requisição autenticada verifica conta ativa e papel por PK.

## Migração e isolamento na v2

V7 converte o singleton legado em PROFESSOR com UUID e conserva revisão, grade, alunos e histórico. Em banco novo descarta a agenda vazia. Se uma carga SQL antiga deixou dados sem conta, a V7 os associa à conta inativa legado@example.invalid. O ADMIN precisa redefinir sua senha e ativá-la para permitir login. No primeiro boot sem ADMIN configure PROFESSOR_EMAIL e PROFESSOR_PASSWORD para um administrador com e-mail diferente do legado. A inserção do primeiro ADMIN define precisa_trocar_senha=true. Até concluir a troca, a conta pode consultar a própria identidade, alterar a senha ou sair. O bootstrap não promove contas, não sobrescreve senhas e preserva a situação das contas existentes. Tokens numéricos da v1 exigem novo login.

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

O campo professor_id das quatro entidades de domínio é obrigatório, herdado de DoProfessor e imutável. O teste offline inicializa os metadados. A confirmação do esquema por ddl-auto=validate depende da execução em PostgreSQL 17.

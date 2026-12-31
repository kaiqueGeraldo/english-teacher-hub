# Teacher Hub · v2.0.0

Cada professor de idiomas organiza seus alunos, horários e acompanhamento pedagógico. Administradores gerenciam contas em `/admin/usuarios` e não possuem agenda. O fluxo começa nas pendências do dia, passa pela preparação e pelo registro das aulas e mantém o histórico de cada aluno.

## Funcionalidades

| Área | O que o professor pode fazer |
| --- | --- |
| Dashboard operacional | Consultar pendências de registro e identificar aulas que precisam de preparação. |
| Agenda semanal | Configurar disponibilidade, criar aulas avulsas e recorrências em lote, alterar ou encerrar horários fixos e tratar exceções pontuais. Remarcações e cancelamentos aceitam motivo opcional. |
| Planejamento e registro pós-aula | Preparar a aula, manter o plano ao remarcar, registrar o que foi trabalhado e corrigir o registro. |
| Perfil do aluno | Consultar dados e combinados, acompanhar a evolução de nível e filtrar o histórico paginado por situação da aula. |
| Inativação assistida | Revisar o impacto de pausar ou inativar um aluno antes de confirmar as alterações na agenda. |
| Compartilhamento | Copiar horários livres da semana sem divulgar nomes ou dados de outros alunos. |

Cada novo professor começa com a agenda vazia. Depois da troca de senha, **Início** e **Agenda** mostram a configuração de disponibilidade.

- **Usar grade sugerida** salva horários de segunda a sexta das 07:00 às 21:00, com intervalo das 11:00 às 12:30 e fins de semana bloqueados.
- **Personalizar grade** permite editar limites, dias e faixas antes de salvar. Cancelar descarta o rascunho.

Até salvar, não há vagas para compartilhar nem horários para agendar. Depois, use **Agenda → Disponibilidade** para ajustes. As grades existentes continuam como estavam, mesmo que nunca tenham sido editadas.

Os horários seguem `America/Sao_Paulo`. Recorrências exigem espaço livre. Só avulsas e remarcações pontuais admitem intervalo ou bloqueio com confirmação explícita. Nenhuma operação admite sobreposição.

## Arquitetura

```text
Navegador → Next.js /api/* (BFF) → Spring Boot → PostgreSQL 17
             Vercel                 Railway       rede privada
```

- **Multi-tenant e RBAC**. O `ADMIN` gerencia contas em `/admin/usuarios` sem agenda ou acesso pedagógico. Cada `PROFESSOR` opera no próprio escopo. A API extrai a identidade do contexto autenticado e as chaves compostas preservam o vínculo por `professor_id`. A exclusão GiST por professor e intervalo permite horários iguais entre professores distintos.
- **Acesso**. Contas novas e senhas redefinidas exigem troca em `/alterar-senha`. Até lá, só são permitidos consulta da identidade, troca e logout. A consulta da conta em cada requisição custa uma leitura e garante revogação imediata do acesso ao desativá-la. A reativação pode voltar a aceitar um JWT ainda válido.
- **Frontend e BFF** em [Next.js 16 com App Router](english-teacher-hub-frontend/) e TypeScript. O BFF restringe rotas e métodos, valida a origem exata nas mutações e envia o JWT ao Spring como Bearer. O navegador recebe o JWT apenas no cookie `eth_session`, com `HttpOnly`, `SameSite=Lax`, `Path=/` e `Secure` em produção. A sessão dura 24 horas. Sair limpa o cookie, sem revogar tokens já emitidos.
- **API** em [Java 21 e Spring Boot 4](english-teacher-hub-backend/). O servidor projeta as recorrências da semana e valida conflitos. As escritas usam lock pessimista na agenda e conferem a `revisao` dentro da transação. Isso serializa gravações, com trava independente para cada professor, e impede que uma tela desatualizada sobrescreva alterações.
- **Persistência** com [Flyway V1–V10](english-teacher-hub-backend/src/main/resources/db/migration/) e Hibernate `ddl-auto: validate`. A extensão `btree_gist` permite restrições de exclusão por intervalo no PostgreSQL. O banco protege as sessões persistidas e a API também verifica as ocorrências projetadas.

## Execução local no Windows

Use PowerShell 5.1 ou superior, Docker Desktop com contêineres Linux, Compose v2 com `--wait` e suporte a `docker desktop start`. Para a interface, instale Node.js 24 e npm. A imagem compila a API com JDK 21. O JDK local só é necessário para executar Maven fora do Docker.

### Configuração inicial

Na raiz, copie os exemplos uma vez, caso os arquivos locais ainda não existam.

```powershell
Copy-Item english-teacher-hub-backend/.env.example english-teacher-hub-backend/.env
Copy-Item english-teacher-hub-frontend/.env.example english-teacher-hub-frontend/.env.local
```

1. No [ambiente do backend](english-teacher-hub-backend/.env.example), mantenha `DB_USERNAME=teacher_hub` ou escolha outro usuário. Preencha `DB_PASSWORD` e `JWT_SECRET` com valores distintos. Para a chave, gere 32 bytes aleatórios em hexadecimal, por exemplo com `openssl rand -hex 32`.
2. Defina `PROFESSOR_EMAIL` e `PROFESSOR_PASSWORD` para criar o primeiro **ADMIN** no primeiro início. A senha exige pelo menos 12 caracteres e no máximo 72 bytes UTF-8. O primeiro login exige a troca da senha antes de acessar o painel. Depois da troca, remova as duas variáveis. Alterá-las não redefine a senha. As credenciais do PostgreSQL também são inicializadas apenas em volume vazio.
3. No [ambiente do frontend](english-teacher-hub-frontend/.env.example), mantenha `APP_ORIGIN=http://localhost:3000` e `API_BASE_URL=http://localhost:8080`. Acesse pelo mesmo endereço configurado em `APP_ORIGIN`.

O Compose publica o PostgreSQL em `127.0.0.1:5433` e injeta a URL interna da API para o banco. Se mudar `DB_PORT`, ajuste também `DB_URL` para executar a API diretamente no host. Mantenha os arquivos locais fora do Git.

### Inicialização

```powershell
.\iniciar.ps1
```

O script verifica a porta 3000, inicia o Docker Desktop se necessário, executa o build multi-stage e aguarda o banco e a API. Instala as dependências com `npm ci` se faltar `node_modules` e inicia o Next em primeiro plano. Abra [localhost:3000](http://localhost:3000), entre com o ADMIN e crie uma conta Professor para configurar a grade semanal.

Para subir apenas banco e API, sem Node ou porta 3000, use o comando abaixo em lugar do anterior.

```powershell
.\iniciar.ps1 -SomenteBackend
Invoke-WebRequest -UseBasicParsing http://localhost:8080/health
```

Para encerrar, interrompa o Next com Ctrl+C e execute `docker compose down` no diretório do backend. O volume do banco é preservado.

## Documentos do aluno na v2.1

O professor acessa a aba **Documentos** no perfil do aluno, inclusive após inativação. Para excluir o cadastro definitivamente, remova os documentos primeiro. O ADMIN continua sem acesso aos arquivos. Em Usuários, a ação rápida abre a assinatura e o menu reúne pagamento, senha e status. Para corrigir um lançamento, escolha **Desfazer pagamento** e confira o vencimento antes de confirmar. A ação restaura apenas o último registro feito a partir da V10 e fica indisponível após salvar a assinatura. Não há movimentação de dinheiro.

Antes do deploy na Railway, defina `STORAGE_PROVIDER=s3` no serviço da API. Crie um bucket privado separado do backup e credenciais de leitura e escrita limitadas a esse bucket. Configure `STORAGE_S3_ENDPOINT=https://<account-id>.r2.cloudflarestorage.com` sem o nome do bucket, `STORAGE_S3_BUCKET`, `STORAGE_S3_ACCESS_KEY`, `STORAGE_S3_SECRET_KEY` e `STORAGE_S3_REGION=auto`. Mantenha as credenciais exclusivamente no backend. A cópia diária do PostgreSQL cobre os metadados. Planeje cópia e restauração separadas dos objetos.

Sem configuração, o backend usa `STORAGE_PROVIDER=local` e `STORAGE_LOCAL_DIR=./.data/storage`. O Compose usa o volume documentos em /app/.data. Não use o disco efêmero da Railway para armazenar documentos. Trocar o provedor exige copiar os objetos preservando as chaves.

| Variável do backend | Padrão | Limite |
| --- | ---: | --- |
| DOCUMENTO_MAX_BYTES | 4194304 | Por arquivo PDF, JPEG ou PNG |
| DOCUMENTO_REQUEST_MAX_BYTES | 4456448 | Multipart completo, incluindo campos e delimitadores |
| DOCUMENTO_MAX_ALUNO | 10 | Documentos por aluno |
| DOCUMENTO_MAX_PROFESSOR_BYTES | 209715200 | Total do professor em bytes |

Ao elevar o limite por arquivo, ajuste o limite da requisição e confira a capacidade do BFF e da hospedagem. Veja o [exemplo de ambiente](english-teacher-hub-backend/.env.example).

## Testes e build

### Backend

Com Docker disponível para o Testcontainers, execute na raiz. O ajuste de Java vale apenas para a sessão atual do PowerShell.

```powershell
$env:JAVA_HOME = "$env:USERPROFILE\.jdks\jdk-21"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
Set-Location english-teacher-hub-backend
.\mvnw.cmd -B verify
```

No Linux, use JDK 21 e `sh ./mvnw -B verify` no módulo. A suíte completa inclui PostgreSQL 17 descartável. Sem Docker, execute apenas unitários e MVC com `.\mvnw.cmd -B "-Dtest=*Test,!*IntegracaoTest" test`.

### Frontend

Em outro terminal na raiz, com o Next parado, execute a análise estática, os testes unitários e de componentes com Vitest e o build de produção.

```powershell
Set-Location english-teacher-hub-frontend
npm.cmd ci
npm.cmd run lint
npm.cmd run typecheck
npm.cmd test
npm.cmd run build
```

### Playwright com API e PostgreSQL reais

**Use um banco descartável.** Os cenários modificam registros e dependem da massa fictícia. Com as portas locais livres e o backend configurado para uma conta de teste, execute na raiz em um terminal dedicado. O nome de projeto separa o volume do ambiente habitual.

```powershell
$env:COMPOSE_PROJECT_NAME = "teacher-hub-e2e"
.\iniciar.ps1 -SomenteBackend
Set-Location english-teacher-hub-backend
$OutputEncoding = [Text.UTF8Encoding]::new($false)
Get-Content -Raw -Encoding UTF8 dev/alunos.sql | docker compose exec -T db psql -v ON_ERROR_STOP=1 -U teacher_hub -d teacher_hub
```

Ajuste `-U` se mudou o usuário. A carga pressupõe um banco de teste novo. Ela cria o professor `demo@example.invalid` com senha aleatória. Pelo painel ADMIN, redefina a senha dessa conta e conclua a troca no login do professor antes de executar a suíte de aulas. Use as credenciais desse professor para os testes. No terminal do frontend, após o build, execute `npm.cmd start`. Em outro terminal na raiz, informe as credenciais descartáveis somente ao processo de teste.

```powershell
Set-Location english-teacher-hub-frontend
npm.cmd run test:e2e:install -- chromium
$conta = Get-Credential -Message "Conta de teste do professor"
$env:PROFESSOR_EMAIL = $conta.UserName
$env:PROFESSOR_PASSWORD = $conta.GetNetworkCredential().Password
$env:E2E_PRODUCTION = "true"
try { npm.cmd run test:e2e } finally {
    Remove-Item Env:PROFESSOR_EMAIL, Env:PROFESSOR_PASSWORD, Env:E2E_PRODUCTION
}
```

Para usar o Chrome instalado, defina `PLAYWRIGHT_CHANNEL=chrome` e dispense a instalação do Chromium. O [CI](.github/workflows/ci.yml) também verifica reinicialização, oito migrations e reaplicação da carga antes dos cenários desktop e celular.

Para incluir a regressão de cancelamento e nova reserva, execute `npm run test:e2e -- contas.spec.ts` no frontend contra um banco descartável. Use `APP_ORIGIN` igual à origem local do Next, `HUB_E2E_CONTAS=1` e as variáveis `PROFESSOR_EMAIL` e `PROFESSOR_PASSWORD` de um ADMIN de teste que já concluiu a troca obrigatória. A suíte cria contas e agendas fictícias. Para o primeiro acesso use `bootstrap.spec.ts` separadamente em localhost:3317, com um banco novo para cada projeto e a senha inicial em `HUB_BOOTSTRAP_TESTE`.

## Produção e CI/CD seletivo

O [workflow](.github/workflows/ci.yml) verifica os dois diretórios de aplicação. Pull requests executam apenas CI. Um push na `main` publica somente os módulos alterados após aprovação de toda a CI selecionada. Mudanças restritas à raiz, documentação ou `.github/` não disparam publicação. Em **Actions → CI/CD → Run workflow**, escolha `main` e marque `deploy_backend`, `deploy_frontend` ou ambos. Outras referências executam apenas a CI selecionada. Sem seleção, nenhum módulo é testado ou publicado.

A CI da API usa Temurin 21, Maven e Testcontainers PostgreSQL 17. A da interface usa Node 24, instalação pelo lockfile, lint, tipos, testes e build. O [teste integrado](.github/integracao.sh) roda uma vez por execução com módulos selecionados, mesmo que precise compilar o outro módulo. Ele verifica V1–V10 no banco, reinício, carga fictícia e Playwright.

Só módulos fora do escopo admitem jobs `skipped`. Quando ambos são selecionados, a Vercel aguarda a CI dos dois módulos e o [deploy da Railway](https://docs.railway.com/cli/up). A CLI deve sair com código zero e emitir `{"status":"success"}` como último evento do próprio deploy após a verificação de prontidão. Ao atualizar a CLI, confira esse formato. Se a Vercel falhar, a nova API continua ativa. Mantenha compatibilidade com a interface anterior e repita apenas o frontend depois da correção.

Pushes e execuções manuais na `main` compartilham uma [fila do GitHub Actions](https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/control-workflow-concurrency) desde a CI até o fim da publicação. Isso reduz o paralelismo e evita publicações simultâneas entre essas execuções. A fila segue a ordem de entrada, sem garantir a ordem dos commits. Para repetir uma publicação, prefira uma nova execução manual na `main` atual.

### GitHub Actions · ambiente `Production`

Em **Settings → Environments**, crie ou abra `Production` e cadastre os cinco valores em **Environment secrets**. Somente os jobs `deploy-backend` e `deploy-frontend` usam esse ambiente. Não é necessário duplicar os valores nos secrets do repositório.

Em **Deployment branches and tags**, limite as publicações à branch `main`. Se houver aprovação obrigatória, cada job de deploy aguardará a liberação do ambiente antes de acessar os secrets.

| Secret | Valor |
| --- | --- |
| `RAILWAY_TOKEN` | Project Token da Railway vinculado ao ambiente de produção do projeto |
| `RAILWAY_SERVICE` | Nome ou ID do serviço da API nesse ambiente |
| `VERCEL_TOKEN` | Token de acesso com permissão de deploy no projeto |
| `VERCEL_ORG_ID` | ID da equipe ou conta proprietária do projeto |
| `VERCEL_PROJECT_ID` | ID do projeto Next.js |

### Railway · variáveis do serviço da API

Use PostgreSQL 17 com volume persistente e rede privada. Nas [referências da Railway](https://docs.railway.com/variables), ajuste `Postgres` ao nome do serviço e confira se `PGHOST` e `PGPORT` são internos.

| Variável | Valor em produção |
| --- | --- |
| `DB_URL` | `jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}` |
| `DB_USERNAME` | `${{Postgres.PGUSER}}` |
| `DB_PASSWORD` | `${{Postgres.PGPASSWORD}}` |
| `JWT_SECRET` | Chave exclusiva e estável, gerada com `openssl rand -hex 32` ou equivalente |
| `PROFESSOR_EMAIL` | Apenas no primeiro boot sem ADMIN. E-mail controlado pelo administrador, diferente do professor legado |
| `PROFESSOR_PASSWORD` | Apenas no primeiro boot sem ADMIN. Senha aleatória selada, mínimo de 12 caracteres e máximo de 72 bytes UTF-8 |
| `JAVA_TOOL_OPTIONS` | `-XX:MaxRAMPercentage=70.0 -XX:+UseSerialGC` |
| `TZ` | `America/Sao_Paulo` |
| `PORT` | Injetada pela Railway, sem configuração manual |

A JVM lê `JAVA_TOOL_OPTIONS` automaticamente e o entrypoint atual também expande a variável. Evite opções que não toleram repetição. Monitore a memória nativa além do heap.

### Vercel · variáveis de servidor em Production

| Variável | Valor em produção |
| --- | --- |
| `API_BASE_URL` | Origem HTTPS pública da API, sem `/api`, por exemplo `https://meu-servico.up.railway.app` |
| `APP_ORIGIN` | Origem HTTPS exata do navegador, por exemplo `https://aulas.example.org`, sem caminho ou curinga |
| `SUPPORT_CONTACT_NAME` | Opcional. Nome exibido no contato. Padrão `Suporte Teacher Hub` |
| `SUPPORT_WHATSAPP` | Opcional. Somente dígitos com DDI e código de área, por exemplo `12025550123` |
| `SUPPORT_EMAIL` | Opcional. Endereço de suporte, por exemplo `suporte@example.org` |
| `SUPPORT_HOURS` | Opcional. Horário de atendimento, por exemplo `Seg a Sex, 09h às 18h (Brasília)` |

Redirecione aliases para a origem canônica. Mantenha essas variáveis sem `NEXT_PUBLIC_` e as credenciais da API fora da Vercel. Após mudanças, publique o frontend novamente.

### Primeiro deploy

**Mantenha o auto-deploy Git desativado na Railway e na Vercel.** Crie serviços sem vincular o repositório ou desconecte as integrações existentes. O [vercel.json](english-teacher-hub-frontend/vercel.json) também desativa deploys Git. As CLIs recebem cada módulo como raiz. Deixe o Root Directory padrão em ambas as plataformas.

1. Provisione o banco na Railway. Confira a versão principal 17 com `SHOW server_version;` e permita a criação de `btree_gist` pela V2 ou instale a extensão previamente.
2. Crie um serviço vazio para a API no mesmo ambiente, configure as variáveis acima e gere o domínio HTTPS. O [railway.toml](english-teacher-hub-backend/railway.toml) seleciona o Dockerfile, aguarda até 180 segundos por `GET /health` e define reinício `ON_FAILURE`. O endpoint retorna 503 até o Spring aceitar tráfego e 200 quando pronto.
3. Crie o projeto Vercel com preset Next.js e Node 24. Configure o domínio canônico e as duas variáveis obrigatórias de Production. O workflow executa `vercel pull`, `vercel build` e `vercel deploy --prebuilt` em produção.
4. Confira os cinco secrets do ambiente `Production` no GitHub. Se ainda não houve publicação, abra **Actions → CI/CD → Run workflow** na `main` e marque `deploy_backend` e `deploy_frontend`. Confira o sucesso da API e, em seguida, da interface.
5. Entre em `/login`, troque a senha temporária e confira `/admin/usuarios`. Remova `PROFESSOR_EMAIL` e `PROFESSOR_PASSWORD` do serviço, aplique a alteração e confirme o login com a nova senha. O bootstrap preserva nome, senha e status de contas existentes. Na atualização da v1, a V7 conserva a conta legada como PROFESSOR. Crie um professor pelo painel se necessário.

### Conferência após publicação

- Verifique HTTP 200 em `GET /health` na API e 401 em `GET /auth/me` sem token.
- Abra o domínio canônico, confira o painel como ADMIN e acesse o dashboard e a agenda com uma conta PROFESSOR. Verifique no navegador as flags do cookie e a ausência do JWT no JSON de login.
- Saia e confirme que as páginas privadas voltam a exigir autenticação. Uma mutação sem `Origin` válido no BFF deve retornar 403.

## Documentação

[Arquitetura e modelo de dados](docs/ARCHITECTURE.md) · [Contrato da API](docs/API_CONTRACT.md) · [Histórico de implementação e validações](docs/TASKS.md)

## Backup diário e restauração

O serviço Railway `postgres-backup-r2` executa [ops/backup](ops/backup/) às 06h UTC (03h em São Paulo) com cron `0 6 * * *`, reinício `NEVER` e sem volume permanente. Para publicar uma atualização, use `railway up ./ops/backup --path-as-root` indicando explicitamente projeto, ambiente e serviço do cron com `-p`, `-e` e `-s`. Use **Run now** para testar e confira a saída do processo. Mantenha o PostgreSQL sem proxy público.

O cron em produção usa as seguintes variáveis.

- `DATABASE_URL` por referência privada `${{Postgres.DATABASE_URL}}`. A conexão exige TLS e hostname interno da Railway.
- `R2_ENDPOINT` da conta Cloudflare, `R2_BUCKET_NAME=teacher-hub-backups`, `R2_ACCESS_KEY_ID` e `R2_SECRET_ACCESS_KEY` com leitura e escrita restritas ao bucket de backups.
- `BACKUP_ENCRYPTION_PASSPHRASE` em uma única linha, mínimo de 20 bytes. Use pelo menos 32 caracteres aleatórios e guarde uma cópia em cofre independente. Preserve as frases antigas até expirarem as cópias correspondentes.

O cron usa pg_dump 17 em formato custom, criptografa com GnuPG AES-256 e envia apenas `teacher-hub/AAAA/MM/DD/HHMMSSZ-<id>.dump.gpg`. Baixa o objeto, compara SHA-256, descriptografa, compara o dump e percorre o arquivo com pg_restore. Sucesso exige saída zero e `backup_ok`. Em caso de `backup_error`, confira a etapa e repita após corrigir. Monitore também a ausência de cópias diárias e configure retenção no bucket. Este processo cobre o banco, inclusive metadados, e não copia os documentos dos alunos.

### Alertas do backup

O monitor **Teacher Hub · Backup PostgreSQL** do Healthchecks.io espera um sinal diário às 06h UTC, com tolerância de 30 minutos. O cron lê `HEALTHCHECKS_URL` no serviço Railway. Trate essa URL como segredo, pois permite simular o resultado. Nunca a coloque em logs, no repositório ou no frontend.

O serviço envia um POST vazio após validar a cópia recuperada do R2. Se a rotina retornar erro, envia o sinal de falha. O monitor avisa por e-mail quando entra em falha ou quando o prazo vence sem sucesso. Também notifica a recuperação. Se o processo for interrompido antes do aviso, a ausência de sinal cobre a falha. Verifique `backup_ok` e `monitor_ok signal=success` na Railway. Se o backup passou e o envio do sinal falhou, confira o objeto e a configuração do monitor antes de repetir a execução.

### Restaurar um .dump.gpg

Baixe o objeto em uma máquina confiável. Use uma base PostgreSQL 17 vazia e isolada para o ensaio, com as credenciais configuradas via serviço libpq e arquivo de senha protegido. O exemplo usa Bash e o serviço local `teacher_hub_restore`. Informe a frase apenas no prompt do GnuPG.

```bash
(
  set -euo pipefail
  umask 077
  dir=$(mktemp -d)
  trap 'rm -f -- "$dir/db.dump" && rmdir -- "$dir"' EXIT
  gpg --output "$dir/db.dump" --decrypt ./backup.dump.gpg
  pg_restore --exit-on-error --single-transaction --no-owner --no-privileges \
    --dbname="service=teacher_hub_restore" "$dir/db.dump"
  psql "service=teacher_hub_restore" -X -v ON_ERROR_STOP=1 \
    -c 'SELECT version, success FROM flyway_schema_history ORDER BY installed_rank'
)
```

Valide contagens e isolamento de titulares antes de usar a base restaurada. Não faça restaurações de teste sobre produção.

### Workflow anterior e arquivos .dump.enc

O [workflow anterior](.github/workflows/backup-postgres.yml) foi desativado no GitHub Actions. O YAML mantém apenas o disparo manual para eventual reativação. Os Secrets e o histórico foram preservados. As instruções abaixo se aplicam apenas a eventuais cópias antigas em formato OpenSSL .dump.enc. Se a cópia veio de um Artifact, extraia o ZIP em diretório privado. AES-CBC não autentica o arquivo. Confira a procedência e o digest do Artifact antes de restaurar.

Em Bash com OpenSSL e cliente PostgreSQL 17, entre nesse diretório. Use como destino um **banco vazio e isolado**, com permissão para instalar btree_gist. O bloco solicita os segredos sem eco e remove o dump em claro ao sair.

```bash
(
  set -euo pipefail
  umask 077
  read -rsp 'Frase secreta do backup: ' BACKUP_ENCRYPTION_PASSPHRASE
  echo
  read -rsp 'URL PostgreSQL do banco vazio: ' RESTORE_DATABASE_URL
  echo
  export BACKUP_ENCRYPTION_PASSPHRASE
  : "${RESTORE_DATABASE_URL:?Destino obrigatório}"
  dump=$(mktemp)
  trap 'rm -f -- "$dump"' EXIT
  openssl enc -d -aes-256-cbc -pbkdf2 -salt -iter 600000 -md sha256 \
    -pass env:BACKUP_ENCRYPTION_PASSPHRASE -in teacher-hub.dump.enc -out "$dump"
  unset BACKUP_ENCRYPTION_PASSPHRASE
  pg_restore --list "$dump" >/dev/null
  pg_restore --single-transaction --exit-on-error --no-owner --no-privileges \
    --dbname="$RESTORE_DATABASE_URL" "$dump"
  psql "$RESTORE_DATABASE_URL" -X -v ON_ERROR_STOP=1 \
    -c 'SELECT version, success FROM flyway_schema_history ORDER BY installed_rank'
)
```

Confira versões, contagens de contas, alunos e sessões e o acesso por professor antes de redirecionar a aplicação. O dump exclui proprietários e privilégios. Reaplique as permissões do ambiente de destino.

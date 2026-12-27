# Teacher Hub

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

- **Frontend e BFF** em [Next.js 16 com App Router](english-teacher-hub-frontend/) e TypeScript. O BFF restringe rotas e métodos, valida a origem exata nas mutações e envia o JWT ao Spring como Bearer. O navegador recebe o JWT apenas no cookie `eth_session`, com `HttpOnly`, `SameSite=Lax`, `Path=/` e `Secure` em produção. A sessão dura 24 horas. Sair limpa o cookie, sem revogar tokens já emitidos.
- **API** em [Java 21 e Spring Boot 4](english-teacher-hub-backend/). O servidor projeta as recorrências da semana e valida conflitos. As escritas usam lock pessimista na agenda e conferem a `revisao` dentro da transação. Isso serializa gravações, com trava independente para cada professor, e impede que uma tela desatualizada sobrescreva alterações.
- **Persistência** com [Flyway V1–V7](english-teacher-hub-backend/src/main/resources/db/migration/) e Hibernate `ddl-auto: validate`. A extensão `btree_gist` permite restrições de exclusão por intervalo no PostgreSQL. O banco protege as sessões persistidas e a API também verifica as ocorrências projetadas.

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

Para usar o Chrome instalado, defina `PLAYWRIGHT_CHANNEL=chrome` e dispense a instalação do Chromium. O [CI](.github/workflows/ci.yml) também verifica reinicialização, sete migrations e reaplicação da carga antes dos cenários desktop e celular.

## Deploy do monorepo

### Railway · PostgreSQL 17 e API

1. Crie um serviço PostgreSQL com volume persistente e versão principal **17**. Confira com `SHOW server_version;`. Garanta que o usuário da aplicação possa criar a extensão `btree_gist` na V2 ou solicite sua instalação prévia no banco de destino. Mantenha o banco na rede privada.
2. Crie outro serviço no mesmo projeto e ambiente a partir do GitHub. Use **Root Directory** `/english-teacher-hub-backend`, builder Dockerfile e o comando de início da imagem. O estágio JDK 21 guarda dependências em camada separada e o runtime JRE 21 executa apenas o JAR como UID 10001.
3. Configure as [referências entre serviços](https://docs.railway.com/variables) abaixo. Substitua `Postgres` pelo nome real do serviço e confira se `PGHOST` e `PGPORT` apontam para o endereço interno.

| Variável da API | Valor |
| --- | --- |
| `DB_URL` | `jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}` |
| `DB_USERNAME` | `${{Postgres.PGUSER}}` |
| `DB_PASSWORD` | `${{Postgres.PGPASSWORD}}` |
| `JWT_SECRET` | Chave exclusiva de produção, aleatória e estável entre deploys |
| `PROFESSOR_EMAIL`, `PROFESSOR_PASSWORD` | Apenas no bootstrap do primeiro ADMIN, mesmo com o prefixo legado |
| `PORT` | Injetada pela Railway. O Spring usa 8080 quando ausente |
| `JAVA_TOOL_OPTIONS` | Opcional. Comece com `-XX:MaxRAMPercentage=60.0 -XX:+ExitOnOutOfMemoryError` e monitore a memória total |

A JVM também lê `JAVA_TOOL_OPTIONS` automaticamente. Como o entrypoint expande a variável, use apenas opções que tolerem repetição, sem agentes, segredos ou argumentos com espaços internos. Reserve memória para threads, metaspace e buffers nativos.

Configure o [healthcheck da Railway](https://docs.railway.com/deployments/healthchecks) em `/health` e gere um domínio público HTTPS para a API. O endpoint retorna 503 enquanto o Spring recusa tráfego e 200 após a inicialização, sem expor detalhes internos. Ele indica prontidão da aplicação e não executa uma consulta ao banco a cada chamada.

### Primeiro administrador em produção

1. Antes de abrir o acesso ao público, configure **somente no serviço da API** um e-mail sob seu controle em `PROFESSOR_EMAIL`. Use um endereço diferente do professor legado. Gere uma senha aleatória exclusiva em um gerenciador de senhas (por exemplo, 32 caracteres ASCII aleatórios) e armazene em `PROFESSOR_PASSWORD` como [variável selada da Railway](https://docs.railway.com/variables). Não reutilize credenciais locais. Não coloque esses valores no Git, na imagem ou no frontend.
2. Inicie uma instância da API. Se ainda não houver ADMIN, o bootstrap grava a conta com hash BCrypt. Ele não promove um professor existente e não redefine uma senha já cadastrada. Se já houver ADMIN, use a conta existente.
3. Pelo frontend HTTPS configurado abaixo, entre em `/login` com a senha temporária e conclua a troca obrigatória em `/alterar-senha`. Confira o redirecionamento para `/admin/usuarios`. A exigência vale apenas para o novo ADMIN provisionado. Contas existentes preservam suas senhas e pendências. Guarde a nova senha no gerenciador e saia.
4. Remova as duas variáveis de bootstrap, aplique o novo deploy com o mesmo banco e confirme o login com a nova senha. Só então libere o acesso. Para operar a agenda, crie uma conta Professor no painel. Contas criadas pelo painel exigem troca no primeiro acesso.

### Vercel · frontend e BFF

Importe o mesmo repositório com **Root Directory** `english-teacher-hub-frontend`, preset Next.js, Node.js 24 e build `npm run build`. Mantenha o runtime de servidor para as rotas `/api/*`.

| Variável de servidor | Exemplo de produção |
| --- | --- |
| `APP_ORIGIN` | `https://aulas.example.org` ou `https://meu-projeto.vercel.app` |
| `API_BASE_URL` | `https://meu-servico.up.railway.app`, sem `/api` |

Use uma origem HTTPS exata por ambiente. Escolha um domínio canônico e redirecione aliases para ele. Para Preview, configure uma URL estável própria e uma API de teste. Não use curingas. O BFF ignora cabeçalhos de proxy ao decidir qual origem aceitar. A variável anterior `BACKEND_API_URL` só é usada na ausência de `API_BASE_URL`.

Não use o prefixo `NEXT_PUBLIC_` nem copie credenciais do backend para a Vercel. Após mudar [variáveis de ambiente](https://vercel.com/docs/environment-variables), faça novo deploy no ambiente afetado.

### Conferência após publicação

- Verifique HTTP 200 em `GET /health` na API e 401 em `GET /auth/me` sem token.
- Abra o domínio canônico, confira o painel como ADMIN e acesse o dashboard e a agenda com uma conta PROFESSOR. Verifique no navegador as flags do cookie e a ausência do JWT no JSON de login.
- Saia e confirme que as páginas privadas voltam a exigir autenticação. Uma mutação sem `Origin` válido no BFF deve retornar 403.

## Documentação

[Arquitetura e modelo de dados](docs/ARCHITECTURE.md) · [Contrato da API](docs/API_CONTRACT.md) · [Histórico de implementação e validações](docs/TASKS.md)

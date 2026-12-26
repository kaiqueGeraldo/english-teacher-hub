# English Teacher Hub

Painel privado para um professor de inglês organizar a semana e retomar o contexto de cada aluno antes da aula.

Fatia 1 validada localmente. Fatia 2 autorizada. Aguardar novo aceite antes da Fatia 3.

JWT de 24 horas. Apenas avulsas e remarcações pontuais podem ocupar INTERVALO ou BLOQUEADO com confirmação explícita e `permitirForaDaGrade: true`. Recorrências exigem LIVRE. Nunca permitir sobreposição. Remarcação para hoje ou dia posterior, inclusive em horário já passado hoje, com destino diferente da origem.

## Executar no Windows

Use JDK 21 em `$env:USERPROFILE\.jdks\jdk-21`, Docker Desktop com Compose, Node 24 e npm. Os comandos usam PowerShell a partir da raiz. Após o login, abra a agenda ou gerencie os alunos pelo menu.

### 1. Configurar o ambiente uma vez

```powershell
Copy-Item english-teacher-hub-backend/.env.example english-teacher-hub-backend/.env
Copy-Item english-teacher-hub-frontend/.env.example english-teacher-hub-frontend/.env.local
```

Preencha `DB_PASSWORD`, `JWT_SECRET`, `PROFESSOR_EMAIL` e `PROFESSOR_PASSWORD` no .env do backend. Use valores sem aspas. Para gerar valores independentes para banco e JWT, execute duas vezes o comando abaixo e use uma saída para cada campo.

```powershell
node -p "require('node:crypto').randomBytes(32).toString('hex')"
```

A senha inicial do professor deve ter pelo menos 12 caracteres e no máximo 72 bytes em UTF-8. Após a primeira inicialização, pode remover as duas variáveis do professor. Mudar esses valores não redefine a senha existente. O PostgreSQL também usa a senha inicial apenas ao criar o volume. Se a porta 5433 já estiver ocupada, ajuste `DB_PORT` e `DB_URL` juntos.

### 2. Subir banco, API e interface

```powershell
.\iniciar.ps1
```

O script verifica a porta 3000 antes de subir os serviços. Se estiver ocupada, ele para com um aviso. Inicia o Docker Desktop se necessário, empacota a API sem testes com o JDK 21 e restaura o ambiente Java anterior. O comando `docker compose up -d --build --wait` aguarda os healthchecks do PostgreSQL 17 em 5433 e da API em 8080. O Flyway aplica V1 e V2 em banco vazio ou apenas V2 em banco com V1.

Em seguida o script executa `npm ci` somente se faltar `node_modules` e mantém `npm run dev` em primeiro plano em [localhost:3000](http://localhost:3000). Para iniciar somente os contêineres e liberar o terminal, use `.\iniciar.ps1 -SomenteBackend`. Essa opção dispensa a porta 3000 e o npm.

Para depurar o Spring fora do contêiner, configure o JDK como na seção de verificações, entre no backend e execute `docker compose stop api`, `docker compose up -d --wait db` e `.\mvnw.cmd spring-boot:run`.

Para carregar **opcionalmente** 14 alunos fictícios em desenvolvimento, abra outro terminal no backend depois da inicialização. Em banco sem grade, a carga também cria a semana atual com os fixos de Lara e Bruno e uma avulsa de duas horas na quinta. Repetir a carga preserva a grade existente.

```powershell
Get-Content -Raw -Encoding UTF8 dev/alunos.sql | docker compose exec -T db psql -v ON_ERROR_STOP=1 -U teacher_hub -d teacher_hub
```

### 3. Montar a semana

Sem a carga fictícia, clique em **Configurar grade** para revisar e confirmar a semana inicial. Cadastre um aluno ativo e escolha um bloco ou **Nova aula**. Use **Toda semana** para um horário fixo. Ao abrir uma aula recorrente, escolha entre alterar só aquela aula ou o horário fixo a partir de uma data futura. **Nova disponibilidade** cria uma versão a partir de um domingo futuro.

Abra [localhost:3000](http://localhost:3000) com as credenciais provisionadas. A URL do navegador precisa coincidir com `APP_ORIGIN`. O BFF usa `BACKEND_API_URL` sem o sufixo /api. Em produção, use HTTPS. Para encerrar, use Ctrl+C no Next e `docker compose down` no backend. O volume mantém os cadastros.

## Verificações

No Windows, antes de rodar Maven manualmente, selecione o JDK 21 apenas na sessão atual. O script de inicialização já configura esse caminho. No backend, com acesso ao Docker, execute os testes com PostgreSQL descartável.

```powershell
$env:JAVA_HOME = "C:\Users\Aluga.com\.jdks\jdk-21"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
.\mvnw.cmd verify
```

Em Linux use `sh ./mvnw verify`. No frontend, após a instalação, execute em sequência com o servidor Next parado.

```powershell
npm.cmd run lint
npm.cmd run typecheck
npm.cmd test
npm.cmd run build
```

Para o Playwright, use um **banco descartável** com apenas a massa fictícia e os dois servidores iniciados. Os testes criam, alteram e excluem registros. Execute no frontend em um terceiro terminal, com `PROFESSOR_EMAIL` e `PROFESSOR_PASSWORD` da conta de teste disponíveis no ambiente do processo. Não grave essas credenciais no frontend.

```powershell
npm.cmd run test:e2e:install -- chromium
npm.cmd run test:e2e
```

Para usar o Google Chrome já instalado, defina `$env:PLAYWRIGHT_CHANNEL="chrome"` em vez de instalar o Chromium. Para reproduzir o fluxo do [CI](.github/workflows/ci.yml), rode `npm.cmd start` após o build no lugar de `npm.cmd run dev` e defina `$env:E2E_PRODUCTION="true"` no terminal dos testes. O CI também verifica a segunda inicialização da API no mesmo banco antes da carga de demonstração.

## Documentação

1. [Arquitetura e modelo de dados](docs/ARCHITECTURE.md) explica a diferença entre mudar uma única aula e mudar o horário fixo.
2. [Contrato da API](docs/API_CONTRACT.md) define as operações compartilhadas entre os dois módulos.
3. [Plano de entrega](docs/TASKS.md) organiza os cenários de aceite por fatia vertical.
4. [Convenções do projeto](AGENTS.md) orienta futuras sessões de desenvolvimento.

## Cenário futuro de acompanhamento (Fatia 3, ainda sem implementação)

Uma aluna tem aula toda quarta das 19h às 20h e toda sexta das 20h às 21h. O professor prepara a aula de quarta, depois a transfere para quinta às 18h. O planejamento acompanha a aula. A quarta fica livre naquela semana, a quinta passa a aparecer ocupada e a sexta continua igual. A mensagem de horários livres omite o nome da aluna. Na semana seguinte, a quarta volta ao horário normal.

Se a mudança para quinta passar a ser permanente, o professor escolhe quando ela começa. O sistema preserva o histórico e mostra eventuais conflitos com planos e exceções futuras antes de confirmar a mudança.

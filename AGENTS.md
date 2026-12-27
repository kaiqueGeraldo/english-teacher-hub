# English Teacher Hub

Fatias 1 a 3 validadas localmente. Polimento autorizado. Aguardar aceite antes da auditoria profunda.

JWT de 24 horas. Apenas avulsas e remarcações pontuais podem ocupar INTERVALO ou BLOQUEADO com confirmação explícita e `permitirForaDaGrade: true`. Recorrências exigem LIVRE. Nunca permitir sobreposição. Remarcação para hoje ou dia posterior, inclusive em horário já passado hoje, com destino diferente da origem.

## Ambiente local

No Windows, antes de qualquer comando Maven, selecione o JDK 21 somente na sessão. Preserve o JDK 25 global. Em Linux e no CI, use o JDK 21 do ambiente.

```powershell
$env:JAVA_HOME = "$env:USERPROFILE\.jdks\jdk-21"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
```

Use `./iniciar.ps1` no Windows para iniciar o Docker Desktop se necessário, compilar a API no estágio de build do Compose, subir os serviços e iniciar o Next. Use `-SomenteBackend` para dispensar o frontend. Imagens `eclipse-temurin:21-jdk` e `postgres:17-alpine`. Portas locais 8080 (API), 5433 (banco) e 3000 (Next). A porta 8085 pertence ao outro projeto. Validar ponta a ponta apenas com API e PostgreSQL reais.

## Ordem de trabalho

1. Ler [arquitetura](docs/ARCHITECTURE.md), [contrato](docs/API_CONTRACT.md) e [fatias](docs/TASKS.md). Resolver divergências primeiro na especificação.
2. Trabalhar por fatia de ponta a ponta. O arquiteto mantém este guia e docs. Backend cuida de `english-teacher-hub-backend/`, frontend de `english-teacher-hub-frontend/`. QA assume `.github/`, arquivos Docker inclusive nos módulos, Compose, exemplos de ambiente, dados fictícios e validação integrada. Coordenador mantém README, .gitignore e integração.
3. Respeitar as fronteiras em trabalho paralelo. Combinar mudanças de contrato antes de alterar clientes ou serviços.

## Convenções

- Manter a referência somente leitura. Limitar a consulta aos dois módulos técnicos, .github e .gitignore de controle-financeiro. Ignorar tarefas, anotações, artefatos e segredos. Nunca transcrever dados do anexo.
- Java 21, pacotes por camada e domínio. Controllers recebem DTOs validados. Serviços controlam transações e invariantes. Repositórios tratam persistência. Erros HTTP centralizados. Usar migrations Flyway novas, sem alterar versões aplicadas.
- Nomes de domínio em português sem diacríticos nos identificadores, banco em snake_case, JSON em camelCase, interface em pt-BR. Datas e horas civis separadas. Centralizar o cálculo da grade no backend.
- Next App Router e TypeScript estrito. Serviços tipados para o BFF, componentes para renderização, hooks para interação. Nunca expor JWT ou segredos ao JavaScript do navegador. Evitar dados pessoais e textos pedagógicos em logs e relatórios.
- Restringir a v1 a alunos, agenda e acompanhamento. Excluir finanças, portal do aluno, múltiplos professores, integrações, notificações e jobs. Combinados são texto livre.
- Antes de entregar, registrar verificações executadas e bloqueios. Cobrir regras com testes, persistência com PostgreSQL real e fluxos críticos com navegador. Não alegar validação de etapas que não rodaram.

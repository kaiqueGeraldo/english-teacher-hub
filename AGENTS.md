# Teacher Hub

A [v2.0.0](https://github.com/kaiqueGeraldo/english-teacher-hub/releases/tag/v2.0.0) é a primeira versão em produção. A tag `v1.0.0` identifica a versão de professor único. Preserve ambas. O [README](README.md) descreve execução e publicação. O [histórico](docs/TASKS.md) distingue verificações anteriores de trabalho em aberto.

## Invariantes de produção

- `ADMIN` gerencia contas em `/admin/usuarios` e não possui agenda. Cada `PROFESSOR` tem sua própria agenda. Obtenha o titular do contexto autenticado e restrinja consultas, escritas e projeções por `professor_id` ou pela relação com o pai. Retorne 404 para recursos de outro titular. Teste com dois professores.
- JWT de 24 horas em cookie `eth_session` HttpOnly. O BFF valida a origem das mutações. O Spring verifica conta ativa, papel e troca de senha a cada requisição autenticada. A troca obrigatória precede a navegação por papel. Não sobrescreva contas no bootstrap. As variáveis iniciais do ADMIN já foram removidas de produção.
- Agenda nova começa sem grade. A primeira gravação exige confirmação. Nas escritas, preserve a trava por professor, a revisão e a validação de conflitos com aulas projetadas e persistidas. A exclusão GiST impede sobreposição por professor. Professores distintos podem usar o mesmo horário.
- Apenas avulsas e remarcações pontuais podem ocupar INTERVALO ou BLOQUEADO com confirmação explícita e `permitirForaDaGrade: true`. Recorrências exigem LIVRE. Remarcação para hoje ou dia posterior, inclusive em horário já passado hoje, com destino diferente da origem. Use `America/Sao_Paulo`.

## Ambiente local

No Windows, antes de qualquer comando Maven, selecione o JDK 21 somente na sessão. Preserve o JDK 25 global. Em Linux e no CI, use o JDK 21 do ambiente.

```powershell
$env:JAVA_HOME = "$env:USERPROFILE\.jdks\jdk-21"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
```

Use `./iniciar.ps1` no Windows para iniciar o Docker Desktop se necessário, compilar a API no estágio de build do Compose, subir os serviços e iniciar o Next. Use `-SomenteBackend` para dispensar o frontend. Imagens `eclipse-temurin:21-jdk` e `postgres:17-alpine`. Portas locais 8080 (API), 5433 (banco) e 3000 (Next). A porta 8085 pertence ao outro projeto. Validar ponta a ponta apenas com API e PostgreSQL reais.

## Ordem de trabalho

1. Ler [arquitetura](docs/ARCHITECTURE.md), [contrato](docs/API_CONTRACT.md) e [entregas](docs/TASKS.md). Resolver divergências primeiro na especificação.
2. Trabalhar por fatia de ponta a ponta. O arquiteto mantém este guia e docs. Backend cuida de `english-teacher-hub-backend/`, frontend de `english-teacher-hub-frontend/`. QA assume `.github/`, arquivos Docker inclusive nos módulos, Compose, exemplos de ambiente, dados fictícios e validação integrada. Coordenador mantém README, .gitignore e integração.
3. Respeitar as fronteiras em trabalho paralelo. Combinar mudanças de contrato antes de alterar clientes ou serviços.

## Convenções

- Manter a referência somente leitura. Limitar a consulta aos dois módulos técnicos, .github e .gitignore de controle-financeiro. Ignorar tarefas, anotações, artefatos e segredos. Nunca transcrever dados do anexo.
- Java 21, pacotes por camada e domínio. Controllers recebem DTOs validados. Serviços controlam transações e invariantes. Repositórios tratam persistência. Erros HTTP centralizados. Usar migrations Flyway novas, sem alterar versões aplicadas.
- Nomes de domínio em português sem diacríticos nos identificadores, banco em snake_case, JSON em camelCase, interface em pt-BR. Datas e horas civis separadas. Centralizar o cálculo da grade no backend.
- Next App Router e TypeScript estrito. Serviços tipados para o BFF, componentes para renderização, hooks para interação. Nunca expor JWT ou segredos ao JavaScript do navegador. Evitar dados pessoais e textos pedagógicos em logs e relatórios.
- Escopo atual de contas, alunos, agenda e acompanhamento pedagógico. Combinados são texto livre. Finanças, portal do aluno, integrações de negócio, notificações e jobs ficam fora do escopo atual.
- Antes de entregar, registrar verificações executadas e bloqueios. Cobrir regras com testes, persistência com PostgreSQL real e fluxos críticos com navegador. Não alegar validação de etapas que não rodaram.

## Evolução e publicação

- Flyway V1–V7 é a base publicada. Para alterar o esquema, crie a próxima migration livre (V8 na base atual) e atualize as verificações de versões no [workflow](.github/workflows/ci.yml) e na [integração](.github/integracao.sh). Teste banco vazio e atualização do esquema anterior.
- Use Node 24 e o lockfile do frontend. Mantenha a lista de rotas do BFF, os tipos e os testes alinhados ao contrato. Ao alterar consultas, verifique índices por professor, paginação e risco de N+1.
- Um push na `main` pode publicar em produção. Preserve a CI seletiva, o ambiente `Production` e a confirmação da Railway antes da Vercel quando ambos mudarem. Mantenha o deploy Git nativo desativado nas duas plataformas. Alterações só em documentação não publicam módulos.
- Ao fechar uma versão, registre o escopo e as evidências em `docs/TASKS.md`. Use uma nova tag para o commit validado. Correções compatíveis incrementam o patch, funcionalidades compatíveis a versão menor e quebras de compatibilidade a maior.

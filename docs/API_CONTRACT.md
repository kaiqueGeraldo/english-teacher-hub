# Teacher Hub · Contrato da API e do BFF na v2.1

## Transporte e respostas

Os caminhos nas tabelas são relativos à API Spring. No navegador, acrescente `/api` para chamar o [BFF](../english-teacher-hub-frontend/src/app/api/%5B...path%5D/route.ts). Por exemplo, `POST /api/auth/login` encaminha para `POST /auth/login`. O BFF aceita apenas os caminhos e métodos previstos. `GET /health` pertence exclusivamente ao Spring.

JSON UTF-8, UUID como string, datas YYYY-MM-DD, horas HH:mm em America/Sao_Paulo. Dia ISO 1 segunda a 7 domingo, exibição iniciando no domingo. Listas paginadas usam page a partir de 0 e size padrão 20, máximo 100. Resposta com itens, page, size e total.

O BFF exige sessão, exceto no login e na limpeza local por logout. Toda mutação, inclusive login e logout, exige `Origin` igual a `APP_ORIGIN`. As respostas do BFF usam `Cache-Control: private, no-store`. Apenas no Spring, `GET /health` é público e retorna 200 quando pronto ou 503 enquanto indisponível, sem corpo. Sucesso 200, criação 201 e saída ou exclusão 204. Erros com codigo, mensagem, campos opcionais e conflitos opcionais (data, inicio, fim, motivo). 400 para formato, 401 sem autenticação, 403 origem recusada, 404 recurso ausente, 409 conflito e 422 regra de negócio inválida. Códigos de conflito incluem SOBREPOSICAO, INDISPONIVEL, VERSAO_DESATUALIZADA, PLANO_PENDENTE, EXCECAO_EXISTENTE, ALUNO_VINCULADO e ESTADO_INVALIDO.

O BFF responde 403 `ORIGEM_INVALIDA` se a origem não conferir, 404 `ROTA_INVALIDA` para caminhos não permitidos nos métodos tratados e 502 `INDISPONIVEL` quando falha a comunicação com a API. Um 401 do Spring fora do login limpa o cookie.

## Identidade e acesso

JWT HS256 com validade de 24 horas, sub UUID e papel. O Spring mantém o envelope de login {token, professor}, inclusive para ADMIN. A identidade contém id, nome, email, papel e precisaTrocarSenha. O BFF devolve apenas a identidade na raiz do JSON e grava o JWT no cookie `eth_session` com `HttpOnly`, `SameSite=Lax`, `Path=/`, `Max-Age=86400` e `Secure` em produção. O campo `campos` dos erros de validação associa cada nome de campo à respectiva mensagem.

Conta ausente ou inativa recebe 401. Com troca pendente, somente GET /auth/me, POST /auth/alterar-senha e POST /auth/logout são autorizados com o token. Demais usos recebem 403 TROCA_SENHA_OBRIGATORIA. Rotas de alunos, dashboard, agenda, grades, recorrências e sessões exigem PROFESSOR. `/admin/**` exige ADMIN. Papel incorreto recebe 403. Identificadores externos ao professor recebem 404. A identidade nunca vem do corpo ou query de domínio.

| Método e caminho | Entrada e saída |
| --- | --- |
| POST /auth/login | email e senha → 200. Spring retorna `{token, professor}`. BFF retorna `{id, nome, email, papel, precisaTrocarSenha}` |
| GET /auth/me | 200 com a identidade da conta autenticada |
| POST /auth/logout | BFF limpa o cookie e retorna 204 mesmo sem sessão ou com a API indisponível, após validar a origem. O JWT emitido não é invalidado pelo logout |
| POST /auth/alterar-senha | senhaAtual e novaSenha diferente → 204, libera a conta |
| GET /admin/usuarios | papel, ativo, busca parcial por nome ou email opcionais → lista de identidades com ativo, criadoEm e totalAlunos |
| POST /admin/usuarios | nome (até 120), email (até 254, único sem distinguir caixa), senhaTemporaria e papel opcional (padrão PROFESSOR) → 201 identidade com troca obrigatória. Email repetido gera 409 |
| PATCH /admin/usuarios/{id}/status | ativo booleano → 204. Desativar a própria conta ou o último ADMIN ativo gera 409 |
| POST /admin/usuarios/{id}/redefinir-senha | senhaTemporaria → 204, exige troca no próximo acesso |

| PATCH /admin/usuarios/{id}/assinatura | plano e valorMensal obrigatórios, proximoVencimento e observacaoCobranca opcionais (ausência limpa). Só para professor, 204 |
| POST /admin/usuarios/{id}/registrar-pagamento | Corpo opcional com proximoVencimento. Só para professor, 204 |
| POST /admin/usuarios/{id}/desfazer-pagamento | ADMIN envia pagamentoId (UUID obrigatório) da listagem. Restaura o vencimento e o instante do pagamento anteriores, inclusive nulos. 204, 404 para alvo administrativo ou inexistente, 409 PAGAMENTO_DESATUALIZADO se indisponível ou divergente |

A listagem inclui pagamentoId e vencimentoAnterior. Só há uma reversão disponível por professor. Cada novo pagamento substitui a anterior. Desfazer ou salvar a assinatura limpa ambos os campos. Pagamentos anteriores à V10 não têm pagamentoId e não admitem reversão. A operação corrige o registro interno sem movimentar dinheiro.

Somente ADMIN acessa cobrança. POST de professor aceita os mesmos campos da assinatura, todos opcionais. plano padrão PADRAO (39,90), FUNDADOR (29,90) ou ISENTO (zero). Valor não negativo com até oito inteiros e duas casas. ADMIN é isento. ISENTO zera valor e vencimento. Registrar pagamento de isento retorna 409 ISENTO. As duas novas mutações retornam 404 para conta administrativa. Observação até 300 caracteres. GET retorna também esses campos, ultimoPagamentoEm (instante), situacaoCobranca (ISENTO, SEM_VENCIMENTO, EM_ATRASO, VENCE_EM_BREVE de hoje até cinco dias inclusive, EM_DIA) e vencimentoSugerido. Pagamento grava o instante atual e usa a data informada ou a sugestão de um mês civil após o maior entre hoje em São Paulo e o vencimento existente. A cobrança nunca muda o acesso.

O primeiro ADMIN provisionado pelo servidor recebe precisaTrocarSenha=true. A senha de bootstrap exige pelo menos 12 caracteres e até 72 bytes UTF-8. Reiniciar a API não altera contas existentes.

Senhas novas e temporárias exigem pelo menos 8 caracteres e até 72 bytes UTF-8. Novos professores recebem uma agenda com revisão zero e nenhuma grade. GET /grades retorna itens vazios até a confirmação explícita da sugestão ou de uma grade personalizada via POST /grades. Nenhuma vaga é oferecida antes disso. A agenda começa sem alunos, aulas ou recorrências. ADMIN não possui agenda.

### Navegação no Next.js

O [proxy](../english-teacher-hub-frontend/src/proxy.ts) consulta `/auth/me` com o cookie e aplica as [regras de sessão](../english-teacher-hub-frontend/src/lib/sessao.ts). Se o serviço estiver indisponível durante a consulta, responde 503. A navegação e a autorização HTTP têm efeitos distintos.

| Estado | Destino na interface |
| --- | --- |
| Sem cookie em página protegida | `/login` |
| Identidade recusada com 401 | Limpar cookie e encaminhar para `/login?motivo=sessao`, preservando o aviso se já estiver no login com motivo |
| Troca obrigatória, independentemente do papel | `/alterar-senha` |
| ADMIN liberado | `/admin/usuarios` |
| PROFESSOR liberado | `/dashboard` como início, com acesso a `/agenda` e `/alunos` |

A desativação impede o uso da sessão na próxima requisição autenticada. Uma conta reativada pode voltar a usar um token ainda válido. O servidor não mantém uma lista de tokens revogados.

## Documentos do aluno

Somente PROFESSOR titular, inclusive para aluno inativo. ADMIN recebe 403 e IDs de outro titular ou aluno recebem 404. Base /alunos/{alunoId}/documentos.

- POST multipart/form-data com arquivo PDF, JPEG ou PNG, titulo obrigatório até 120, categoria CONTRATO, AUTORIZACAO, COMPROVANTE, MATERIAL ou OUTRO e observacao opcional até 300. Retorna 201 com id, titulo, categoria, nomeOriginal, contentType, tamanhoBytes, observacao e criadoEm. Formato inválido recebe 400, excesso de tamanho 413 e cota esgotada 409.
- GET retorna itens do mais novo ao mais antigo, totalDocumentos, limiteDocumentos, bytesUsadosProfessor, limiteBytesProfessor e limiteBytesArquivo. Sem chaves ou URLs de armazenamento.
- GET /{documentoId}/download aceita modo=attachment (padrão) ou inline. Stream privado com no-store, nosniff, nome seguro e CSP sandbox em inline.
- DELETE /{documentoId} retorna 204. DELETE do aluno com documentos retorna 409 DOCUMENTOS_VINCULADOS.

## Alunos e histórico

Busca parcial por `nome` sem distinguir maiúsculas, ordenação por nome e id. Limites em caracteres para nome (150), email (254), whatsapp (E.164, sinal + seguido por 8 a 15 dígitos, primeiro diferente de zero), objetivo (1000) e cada observação (5000). Opcionais vazios equivalem a null.

| Método e caminho | Entrada e saída |
| --- | --- |
| GET /alunos | Query opcional `nome`, `status`, `page` e `size` → página de alunos |
| POST /alunos | Dados de aluno → aluno com id e versao |
| GET /alunos/{id} | Aluno completo |
| GET /alunos/{id}/impacto-inativacao | {revisao, recorrencias, aulasFuturas, comPlanejamento}. Conta horários vigentes ou futuros, sessões AGENDADA já gravadas com início futuro e o subconjunto com plano. Projeções cessam pelo corte do horário, sem duplicar a contagem |
| PUT /alunos/{id} | Dados completos e versao atual → aluno atualizado. Se nivel mudar, registrarEvolucaoNivel (opcional, padrão true) grava a mudança na mesma transação com observacaoNivel opcional (até 500 caracteres). false permite correção sem registro. Nível inalterado e criação não geram histórico. Ao pausar ou inativar com vínculos futuros, exigir encerrarVinculosFuturos=true e revisao da prévia. Sem confirmação, 409 ALUNO_VINCULADO. Revisão divergente ou ausente na confirmação, 409 VERSAO_DESATUALIZADA. Preservar planos e histórico |
| DELETE /alunos/{id} | Query versao obrigatória. 409 DOCUMENTOS_VINCULADOS se houver documentos ou ALUNO_VINCULADO para qualquer recorrência ou sessão, passada ou futura |
| GET /alunos/{id}/perfil | aluno, revisao, proximaAula com plano ou nula, ultimasDificuldades (três registros mais recentes com dificuldade, data e categorias), recorrencias atuais e futuras e evolucoesNivel (lista vazia ou itens {id, nivelAnterior, nivelNovo, dataMudanca, observacao} por dataMudanca e instante de criação decrescentes, data civil de São Paulo) |
| DELETE /alunos/{alunoId}/evolucoes-nivel/{evolucaoId} | 204 sem alterar o nível atual. 404 se o registro não existir ou pertencer a outro aluno. Excluir o aluno remove seus marcos em cascata |
| GET /alunos/{id}/historico | Query page, size e status opcional (REALIZADA, AGENDADA, CANCELADA ou REMARCADA). Filtrar antes de paginar. Total corresponde ao filtro mesmo em páginas vazias. Retornar plano, registro, motivo e referências de remarcação |

Dados obrigatórios de aluno incluem nome, nivel (A1, A2, B1, B2, C1, C2), objetivo, cor hexadecimal #RRGGBB e status (ATIVO, PAUSADO, INATIVO). menorDeIdade (padrão false) exige responsavelNome (120) e responsavelWhatsapp (E.164) ou responsavelEmail (160). responsavelParentesco (60) é opcional. Para menores, contatos próprios são opcionais. Para adultos, exigir whatsapp ou email próprio e limpar os quatro campos do responsável. Os campos acompanham o aluno na lista e no perfil e ficam fora da exportação de vagas. observacoes e observacoesCombinado são textos opcionais. Só ATIVO pode receber novas aulas ou regras. Ver política de transição na arquitetura.

## Início

| Método e caminho | Entrada e saída |
| --- | --- |
| GET /dashboard | Sem parâmetros → `{hoje, revisao, disponibilidadeConfigurada, resumoSemana, aulasHoje, pendenciasRegistro, proximasSemPlanejamento, distribuicaoSemana, proximasAulas}` |

`disponibilidadeConfigurada` indica se existe grade vigente hoje, independentemente do número de vagas ou da revisão. Listas no formato de aula resumida, sem textos pedagógicos. Domingo a sábado, excluindo cancelamentos e origens remarcadas. resumoSemana contém totalAulas, realizadas, restantes (agendadas ainda por iniciar na semana), aulasHoje, pendenciasRegistro (total global de agendadas já iniciadas), alunosAtivos, minutosSemanais (soma das durações de realizadas e agendadas) e semPlanoProximos7Dias (tamanho da lista de preparação). distribuicaoSemana contém sete itens {data, totalAulas, realizadas, agendadas}, de domingo a sábado, incluindo dias vazios e contando pendentes como agendadas. proximasAulas traz até cinco AGENDADA com início estritamente futuro, em ordem crescente, sem limite de sete dias. Aulas de hoje em ordem de início, dez pendências mais recentes e agendadas sem plano em ordem crescente nos próximos sete dias, até o mesmo horário inclusive.

## Agenda e acompanhamento

As listas de grades e recorrências retornam `{revisao, itens}`. Recursos individuais vêm junto com `revisao` na chave `grade`, `recorrencia` ou `sessao`. Alteração de fixo retorna `anterior` e `nova`, remarcação retorna `origem` e `destino`. Semana inclui `hoje` no fuso de negócio. Para contas sem grade, `grade` é nula e os dias têm blocos vazios. A proposta inicial usa `POST /grades` com vigência solicitada no domingo da semana atual. Na primeira confirmação, o servidor grava vigenteDesde=2019-12-29 para permitir avulsas retroativas dentro dos limites diários. Versões existentes permanecem inalteradas. A gravação aceita no máximo cinco faixas por dia, incluindo intervalos e bloqueios. Cada bloco sem aula dura 30 minutos. Um bloco AULA abrange a sessão inteira na chave `sessao`.

Consultas de agenda incluem revisao numérica. POST e PUT desta seção recebem revisao no corpo e retornam a nova revisao junto ao recurso. Após sucesso recarregar semana e perfil afetados. Em conflito manter dados digitados e oferecer atualização somente para 409 VERSAO_DESATUALIZADA. Sem reenvio automático.

| Método e caminho | Entrada e saída |
| --- | --- |
| GET /agenda/semana | Query inicio com domingo → inicio, fimExclusivo, grade, dias com data e blocos ordenados |
| GET /agenda/livres | Mesma query → inicio, faixas livres agrupadas por data e texto pronto para copiar, sem dados pessoais |
| GET /grades | Versões ordenadas com id, vigenteDesde, inicio, fim e faixas |
| POST /grades | vigenteDesde opcional (domingo atual por padrão), inicio, fim, faixas completas com diaSemana, inicio, fim e tipo LIVRE, INTERVALO ou BLOQUEADO → grade. Na semana atual reutiliza a versão do domingo ou cria uma sem alterar semanas anteriores. Com base existente é possível agendar um domingo futuro ainda livre |
| PUT /grades/{id} | Mesmos dados. Editar só versão futura sem mudar vigenteDesde → grade |
| DELETE /grades/{id} | Query revisao obrigatória → 204. Exclui versão futura ou do domingo atual com antecessora. Preserva histórico e base única. Sob trava, valida a disponibilidade anterior até a próxima versão exclusiva. 409 se revisão obsoleta, versão protegida ou conflito com fixo ou aula ocupante (data, início, fim e motivo). Recarregar após sucesso |
| GET /recorrencias | Query alunoId opcional e futuras=true opcional para trazer apenas regras com ocorrência futura não cancelada nem remarcada → itens com regras e vigências |
| POST /recorrencias | alunoId, diaSemana, inicio, fim, desde e ateExclusivo opcional → regra com id |
| POST /recorrencias/lote | revisao, alunoId, desde, ateExclusivo opcional e itens (1 a 7 horários com diaSemana, inicio, fim) → 201 {revisao, itens} com regras independentes. Cancelamentos e origens remarcadas liberam a data para outra regra, mantendo conflitos nas demais ocorrências. Uma única revisão. Qualquer erro desfaz tudo e a mensagem indica o item, o dia da semana e o horário de cada item inválido na validação de negócio. O código HTTP e o código de erro seguem a primeira falha |
| POST /recorrencias/{id}/alteracoes | efetivaEm, diaSemana, inicio, fim → regra anterior encerrada e nova regra com anteriorId, herdando limite final |
| POST /recorrencias/{id}/encerramento | revisao e efetivaEm a partir do início (inclusive a primeira aula, nunca antes de hoje ou sobre uma aula já iniciada hoje) → limite exclusivo mesmo sem fim anterior. Cancela raízes agendadas sem plano desde o corte. Plano pendente bloqueia tudo com 409 PLANO_PENDENTE |
| POST /sessoes | alunoId, data, inicio, fim, permitirForaDaGrade opcional (false por padrão) → sessão avulsa |
| GET /sessoes/{ref} | Sessão completa, plano e registro opcionais |
| POST /sessoes/{ref}/cancelamento | revisao e motivo opcional → sessão CANCELADA |
| POST /sessoes/{ref}/remarcacao | data, inicio, fim, permitirForaDaGrade opcional (false por padrão), motivo opcional → origem REMARCADA e destino AGENDADA |
| PUT /sessoes/{ref}/planejamento | tema obrigatório, materiais e tarefa opcionais → sessão com plano |
| PUT /sessoes/{ref}/registro | resumo obrigatório, avancos, dificuldades e categorias → sessão REALIZADA com registro. Permitir correção do registro |

Bloco contém inicio, fim, tipo (BLOQUEADO, INTERVALO, LIVRE ou AULA). AULA contém sessão resumida com ref, id opcional, alunoId, nome, cor, data, inicio, fim, status e recorrenciaId opcional. O motivo aceita até 300 caracteres. O servidor remove espaços nas pontas e grava null para ausência ou texto em branco. Cada alteração guarda o motivo na origem, sem copiá-lo para o destino. No detalhe e no histórico, cada item de origens inclui também o seu motivo. Sessão detalhada acrescenta motivo, remarcadaDeId e destinoId opcionais, plano e registro. Usar ref estável `r_{uuidDaRegra}_{YYYY-MM-DD}` para raízes recorrentes inclusive materializadas e `s_{uuidDaSessao}` para avulsas e destinos. Resolver a raiz persistida primeiro. Sem raiz validar vigência e dia antes de projetar.

Permitir plano, cancelamento e remarcação em AGENDADA. Apenas avulsas e remarcações pontuais podem ocupar INTERVALO ou BLOQUEADO com confirmação explícita e `permitirForaDaGrade: true`. Recorrências exigem LIVRE. Nunca permitir sobreposição. Remarcação para hoje ou dia posterior, inclusive em horário já passado hoje, com destino diferente da origem. Sem a confirmação, responder 409 INDISPONIVEL. A exceção não amplia os limites diários da grade. Registro a partir do início da aula em AGENDADA ou REALIZADA. CANCELADA e REMARCADA são terminais. Categorias de dificuldade sem duplicatas entre Speaking, Listening, Grammar, Vocabulary e Pronunciation. Exibir links de materiais apenas com protocolo HTTP ou HTTPS. A cópia de horários usa a área de transferência local com alternativa de seleção manual.

### Planejamento, registro, histórico e horários livres

Os PUTs de planejamento e registro recebem campos no primeiro nível junto com revisao e retornam {revisao, sessao}. A sessão detalhada inclui planejamento {tema, materiais, tarefa} e registro {resumo, avancos, dificuldades, categorias}, ambos anuláveis. Categorias omitidas equivalem a []. No perfil, proximaAula é a primeira AGENDADA com início futuro, no formato detalhado. ultimasDificuldades contém {data, dificuldades, categorias}. O histórico inclui imediatamente REALIZADA, CANCELADA e REMARCADA mesmo com horário futuro. AGENDADA inclui somente pendências persistidas ou projetadas com início até agora em America/Sao_Paulo. Ordenar por data e hora agendadas decrescentes. A exportação retorna {revisao, inicio, dias: [{data, faixas: [{inicio, fim}]}], texto}, omitindo dias sem vagas e blocos já iniciados. Texto simples sem marcação, com período, horário de Brasília, dias separados por linha em branco, uma faixa por linha (`• 07:00 às 11:00`) e pergunta final quando houver vagas.

### Agenda e perfil

- Tema limitado a 150 caracteres. Materiais, tarefa, resumo, avanços e dificuldades aceitam até 5000 caracteres cada. A interface converte o último dia inclusivo para ateExclusivo somando um dia civil.
- Aulas resumidas e detalhadas incluem temPlanejamento, remarcacoesCount e origens, uma lista de {data, inicio, fim, motivo} da origem imediata até a primeira aula. Na semana e no dashboard, motivo é nulo e o conteúdo pedagógico é omitido. O campo pendente indica AGENDADA com início já alcançado em São Paulo.
- Perfil inclui contadores {realizadas, pendentes, remarcadas, canceladas} com as mesmas regras temporais do histórico, sem filtro ou paginação. Remarcadas conta as origens com status REMARCADA.

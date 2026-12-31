"use client";

import { useEffect, useState } from "react";
import { useConta } from "@/components/AreaPrivada";
import { useConfirm } from "@/components/ConfirmModalProvider";
import { AcoesUsuario } from "@/components/AcoesUsuario";
import { AcessoUsuario } from "@/components/AcessoUsuario";
import { alterarStatus, desfazerPagamento, listarUsuarios, registrarPagamento, situacoes, type Usuario } from "@/services/usuarios";
import { Cobranca, EditarAssinatura, ResumoCobranca } from "@/components/Assinatura";
import { brasileira } from "@/lib/datas";
import { ErroApi, mensagem } from "@/services/api";
import { useToast } from "@/components/Toast";

export function Usuarios() {
  const conta = useConta();
  const confirmar = useConfirm();
  const { toast, anunciar } = useToast();
  const [lista, definir] = useState<Usuario[]>();
  const [versao, atualizar] = useState(0);
  const [erro, informar] = useState("");
  const [ocupado, ocupar] = useState(false);
  const [modal, abrir] = useState<Usuario | "novo">();
  const [assinatura, editar] = useState<Usuario>();
  const [situacao, filtrar] = useState("");
  const [busca, buscar] = useState("");
  const [papel, filtrarPapel] = useState("");
  const [status, filtrarStatus] = useState("");

  useEffect(() => {
    const controle = new AbortController();
    const { signal } = controle;
    listarUsuarios(signal).then(dados => {
      if (!signal.aborted) definir(dados);
    }).catch(e => { if (!signal.aborted) informar(mensagem(e)); });
    return () => controle.abort();
  }, [versao]);

  function recarregar() {
    informar("");
    atualizar(v => v + 1);
  }

  async function alternar(u: Usuario) {
    if (u.id === conta.id || ocupado) return;
    const acao = u.ativo ? "Desativar" : "Ativar";
    if (!await confirmar({
      title: acao + " usuário?",
      description: u.ativo ? `O acesso de ${u.email} será revogado imediatamente. Os dados serão preservados.`
        : `${u.email} poderá voltar a acessar o Teacher Hub.`,
      variant: u.ativo ? "danger" : "default", confirmLabel: acao,
    })) return;
    ocupar(true);
    try {
      await alterarStatus(u.id, !u.ativo);
      definir(atual => atual?.map(item => item.id === u.id ? { ...item, ativo: !u.ativo } : item));
      informar("");
    } catch (e) {
      informar(mensagem(e));
    } finally {
      ocupar(false);
    }
  }

  async function pagar(u: Usuario) {
    if (ocupado || !await confirmar({
      title: "Registrar pagamento?",
      description: u.nome + " · Próximo vencimento em " + brasileira(u.vencimentoSugerido) + ".",
      confirmLabel: "Confirmar pagamento",
    })) return;
    ocupar(true);
    try {
      await registrarPagamento(u.id, u.vencimentoSugerido);
      recarregar();
    } catch (e) {
      informar(mensagem(e));
    } finally {
      ocupar(false);
    }
  }

  async function desfazer(u: Usuario) {
    if (ocupado || !u.pagamentoId) return;
    const efeito = u.vencimentoAnterior
      ? "O vencimento voltará para " + brasileira(u.vencimentoAnterior) + "."
      : "A assinatura ficará sem vencimento.";
    if (!await confirmar({
      title: "Desfazer último pagamento?",
      description: `${u.nome} (${u.email}). ${efeito} Isso corrige apenas o registro, sem devolver dinheiro.`,
      confirmLabel: "Desfazer pagamento", variant: "danger",
    })) return;
    ocupar(true);
    try {
      await desfazerPagamento(u.id, u.pagamentoId);
      recarregar();
      anunciar("Pagamento desfeito.");
    } catch (e) {
      if (e instanceof ErroApi && e.codigo === "PAGAMENTO_DESATUALIZADO") recarregar();
      informar(mensagem(e));
    } finally {
      ocupar(false);
    }
  }

  function fechar(salvo: boolean) {
    abrir(undefined);
    if (!salvo) return;
    if (modal && modal !== "novo" && modal.id === conta.id) window.location.replace("/alterar-senha");
    else recarregar();
  }

  const termo = busca.trim().toLowerCase();
  const visiveis = lista?.filter(u => (!situacao || (u.papel === "PROFESSOR" && u.situacaoCobranca === situacao))
    && (!papel || u.papel === papel) && (!status || String(u.ativo) === status)
    && (u.nome.toLowerCase().includes(termo) || u.email.toLowerCase().includes(termo)));

  return <section className="editor">
    {toast}
    <div className="acoes justify-between">
      <h1>Usuários</h1>
      <button className="primario" onClick={() => abrir("novo")}>+ Novo usuário</button>
    </div>
    <div className="resumo-contas">
      <div className="lista">Total<strong>{lista?.length ?? "—"}</strong></div>
      <div className="lista">Professores ativos<strong>{lista?.filter(u => u.ativo && u.papel === "PROFESSOR").length ?? "—"}</strong></div>
      <div className="lista">Inativos<strong>{lista?.filter(u => !u.ativo).length ?? "—"}</strong></div>
    </div>
    {lista && <ResumoCobranca lista={lista} />}
    {erro && <p role="alert">{erro} <button onClick={recarregar}>Atualizar lista</button></p>}
    <div className="lista lista-contas">
      <div className="filtros-contas">
        <label>Buscar<input type="search" placeholder="Nome ou e-mail" value={busca} onChange={e => buscar(e.target.value)} /></label>
        <label>Papel<select value={papel} onChange={e => filtrarPapel(e.target.value)}>
          <option value="">Todos</option><option value="PROFESSOR">Professores</option><option value="ADMIN">Administradores</option>
        </select></label>
        <label>Cobrança<select value={situacao} onChange={e => filtrar(e.target.value)}>
          <option value="">Todas</option>
          {Object.entries(situacoes).map(([valor, nome]) => <option key={valor} value={valor}>{nome}</option>)}
        </select></label>
        <label>Status<select value={status} onChange={e => filtrarStatus(e.target.value)}>
          <option value="">Todos</option><option value="true">Ativos</option><option value="false">Inativos</option>
        </select></label>
      </div>
      {!lista && !erro && <p className="vazio">Carregando usuários…</p>}
      {visiveis?.length === 0 && <p className="vazio">Nenhum usuário encontrado.</p>}
      {!!visiveis?.length && <div className="linha-conta cabecalho-contas">
        <span>Usuário</span><span>Papel</span><span>Assinatura</span><span>Status</span><span className="text-right">Ações</span>
      </div>}
      {visiveis?.map(u => <article key={u.id} aria-label={u.nome} className="linha-conta">
        <div className="min-w-0"><p className="truncate font-medium" title={u.nome}>{u.nome}</p>
          <p className="muted truncate" title={u.email}>{u.email}</p></div>
        <div><span className="nivel">{u.papel === "ADMIN" ? "Admin" : "Professor"}</span>
          {u.papel === "PROFESSOR" && <p className="muted mt-1">{u.totalAlunos} {u.totalAlunos === 1 ? "aluno" : "alunos"}</p>}</div>
        {u.papel === "PROFESSOR" ? <Cobranca usuario={u} /> : <span className="muted">—</span>}
        <div className="estado-conta"><span className={"status " + (u.ativo ? "ATIVO" : "INATIVO")}>{u.ativo ? "Ativo" : "Inativo"}</span>
          {u.precisaTrocarSenha && <p className="text-sm text-amber-800 mt-1">Troca pendente</p>}</div>
        <AcoesUsuario usuario={u} proprio={u.id === conta.id} ocupado={ocupado}
          editar={() => editar(u)} pagar={() => pagar(u)} desfazer={() => desfazer(u)}
          redefinir={() => abrir(u)} alternar={() => alternar(u)} />
      </article>)}
    </div>
    {assinatura && <EditarAssinatura usuario={assinatura} fechar={salvo => {
      editar(undefined);
      if (salvo) recarregar();
    }} />}
    {modal && <AcessoUsuario usuario={modal === "novo" ? undefined : modal} fechar={fechar} />}
  </section>;
}

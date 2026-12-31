"use client";

import { useToast } from "@/components/Toast";
import Link from "next/link";
import { ChevronLeft, ChevronRight, Pencil, Plus, Search, Trash2, Users } from "lucide-react";
import { useState } from "react";
import { useAlunos } from "@/hooks/useAlunos";
import { situacoes, type Aluno, type Status } from "@/types/aluno";
import { formatarTelefone } from "@/lib/telefone";
import { useConfirm } from "@/components/ConfirmModalProvider";
import { excluir, mensagem } from "@/services/api";
import { Cadastro, type Acao } from "@/components/Cadastro";

function iniciais(nome: string) {
  const partes = nome.trim().split(/\s+/);
  return (partes[0][0] + (partes.length > 1 ? partes[partes.length - 1][0] : "")).toUpperCase();
}

export function Alunos() {
  const { dados, erro, filtros, buscar } = useAlunos();
  const confirmar = useConfirm();
  const [removendo, remover] = useState(false);
  const [falha, informar] = useState("");
  const [acao, abrir] = useState<Acao>();
  const { toast, anunciar } = useToast();
  const filtrado = Boolean(filtros.nome || filtros.status);
  function concluir(texto?: string) {
    abrir(undefined);
    anunciar(texto || "");
    if (texto || acao?.tipo === "editar") buscar({ page: filtros.page });
  }

  async function excluirAluno(aluno: Aluno) {
    if (removendo || !await confirmar({
      title: "Excluir aluno?", description: <>Excluir <strong>{aluno.nome}</strong>? Essa ação não pode ser desfeita.</>,
      confirmLabel: "Confirmar exclusão", variant: "danger",
    })) return;
    remover(true);
    informar("");
    try {
      await excluir(aluno);
      concluir("Aluno excluído.");
    } catch (e) {
      informar(mensagem(e));
      buscar({ page: filtros.page });
    } finally {
      remover(false);
    }
  }

  return <>
    <div className="flex items-center justify-between gap-2 mb-7">
      <h1>Alunos</h1>
      <button className="primario" onClick={() => abrir({ tipo: "novo" })}><Plus /> Novo aluno</button>
    </div>
    {toast}
    {falha && <p role="alert">{falha}</p>}
    <section className="lista" aria-label="Lista de alunos">
      <div className="flex flex-wrap gap-3 p-5">
        <label className="busca">
          <Search size={18} />
          <input type="search" aria-label="Buscar por nome" placeholder="Buscar por nome" maxLength={150}
            value={filtros.nome} onChange={e => buscar({ nome: e.target.value })} />
        </label>
        <select aria-label="Filtrar por status" value={filtros.status}
          onChange={e => buscar({ status: e.target.value as Status | "" })}>
          <option value="">Todos os status</option>
          {Object.entries(situacoes).map(([key, val]) => <option key={key} value={key}>{val}</option>)}
        </select>
      </div>
      {erro ? <div className="vazio"><p role="alert">{erro}</p>
        <button className="neutro" onClick={() => buscar({ page: filtros.page })}>Tentar novamente</button>
      </div> : !dados ? <p role="status" className="vazio">Carregando alunos…</p> :
        !dados.total ? <div className="vazio">
          <Users size={34} />
          <h2>{filtrado ? "Nenhum aluno encontrado" : "Nenhum aluno cadastrado"}</h2>
          {filtrado ? <button className="neutro" onClick={() => buscar({ nome: "", status: "" })}>Limpar filtros</button>
            : <p>Use “Novo aluno” para fazer o primeiro cadastro.</p>}
        </div> : <>
          <table>
            <thead><tr><th>Aluno</th><th>Contato</th><th>Nível</th><th>Status</th><th className="text-right">Ações</th></tr></thead>
            <tbody>
              {dados.itens.map(aluno => <Linha key={aluno.id} aluno={aluno} abrir={abrir} excluir={removendo ? undefined : excluirAluno} />)}
            </tbody>
          </table>
          <div className="rodape">
            <span>{dados.total} {dados.total === 1 ? "aluno" : "alunos"}</span>
            <button className="icone ml-auto" aria-label="Página anterior" disabled={!dados.page} onClick={() => buscar({ page: dados.page - 1 })}><ChevronLeft /></button>
            <span>{dados.page + 1} de {Math.ceil(dados.total / dados.size)}</span>
            <button className="icone" aria-label="Próxima página" disabled={(dados.page + 1) * dados.size >= dados.total} onClick={() => buscar({ page: dados.page + 1 })}><ChevronRight /></button>
          </div>
        </>}
    </section>
    {acao && <Cadastro acao={acao} concluir={concluir} />}
  </>;
}

function Linha({ aluno, abrir, excluir }: { aluno: Aluno; abrir: (acao: Acao) => void; excluir?: (aluno: Aluno) => void }) {
  return <tr>
    <td><div className="flex items-center gap-3">
      <span aria-hidden className="avatar" style={{ backgroundColor: aluno.cor + "24", borderColor: aluno.cor }}>{iniciais(aluno.nome)}</span>
      <Link className="underline" href={"/alunos/" + aluno.id}><strong>{aluno.nome}</strong></Link>
      {aluno.menorDeIdade && <span className="chip">Menor</span>}
    </div></td>
    <td className="muted">
      {aluno.menorDeIdade && !aluno.email && !aluno.whatsapp && <>
        <strong>Responsável</strong>
        <div>{aluno.responsavelEmail}</div>
        <div>{aluno.responsavelWhatsapp && formatarTelefone(aluno.responsavelWhatsapp)}</div>
      </>}
      <div>{aluno.email}</div><div>{aluno.whatsapp && formatarTelefone(aluno.whatsapp)}</div></td>
    <td><span className="nivel">{aluno.nivel}</span></td>
    <td><span className={`status ${aluno.status}`}>{situacoes[aluno.status]}</span></td>
    <td><div className="flex justify-end gap-1">
      <button className="icone" aria-label={`Editar ${aluno.nome}`} title="Editar" onClick={() => abrir({ tipo: "editar", aluno })}><Pencil /></button>
      <button className="icone excluir" aria-label={`Excluir ${aluno.nome}`} title="Excluir" disabled={!excluir} onClick={() => excluir?.(aluno)}><Trash2 /></button>
    </div></td>
  </tr>;
}

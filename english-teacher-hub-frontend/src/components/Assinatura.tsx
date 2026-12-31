import { useState, type FormEvent } from "react";
import { brasileira, hojeSP } from "@/lib/datas";
import { mensagem } from "@/services/api";
import { salvarAssinatura, situacoes, type Assinatura, type Plano, type Usuario } from "@/services/usuarios";
import { Modal } from "./Modal";

const moeda = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" });
const planos = { FUNDADOR: "Fundador", PADRAO: "Padrão", ISENTO: "Isento" };
const valores = { FUNDADOR: 29.9, PADRAO: 39.9, ISENTO: 0 };

export function lerAssinatura(form: FormData): Assinatura {
  return {
    plano: form.get("plano") as Plano, valorMensal: Number(form.get("valorMensal")),
    proximoVencimento: form.get("proximoVencimento")?.toString() || null,
    observacaoCobranca: form.get("observacaoCobranca")?.toString().trim() || null,
  };
}

export function CamposAssinatura({ atual }: { atual?: Usuario }) {
  const [plano, selecionar] = useState<Plano>(atual?.plano ?? "PADRAO");
  const [valor, mudar] = useState(String(atual?.valorMensal ?? valores.PADRAO));
  return <fieldset className="cartao grid gap-3 sm:grid-cols-2">
    <legend className="font-semibold">Plano e mensalidade</legend>
    <label>Plano<select name="plano" value={plano} onChange={e => {
      const novo = e.target.value as Plano;
      selecionar(novo);
      mudar(valores[novo].toFixed(2));
    }}>
      {(Object.keys(planos) as Plano[]).map(p => <option key={p} value={p}>
        {planos[p]} {p !== "ISENTO" && moeda.format(valores[p])}
      </option>)}
    </select></label>
    <label>Valor mensal (R$)<input name="valorMensal" type="number" min="0" max="99999999.99" step="0.01"
      required readOnly={plano === "ISENTO"} value={valor} onChange={e => mudar(e.target.value)} /></label>
    {plano !== "ISENTO" && <label>Próximo vencimento<input name="proximoVencimento" type="date"
      defaultValue={atual?.proximoVencimento ?? ""} /></label>}
    <label className="col-span-full">Observação de cobrança<textarea rows={2} name="observacaoCobranca"
      maxLength={300} defaultValue={atual?.observacaoCobranca ?? ""} /></label>
  </fieldset>;
}

export function EditarAssinatura({ usuario, fechar }: { usuario: Usuario; fechar: (salvo: boolean) => void }) {
  const [erro, informar] = useState("");
  const [ocupado, ocupar] = useState(false);
  async function salvar(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (ocupado) return;
    ocupar(true);
    try {
      await salvarAssinatura(usuario.id, lerAssinatura(new FormData(e.currentTarget)));
      fechar(true);
    } catch (e) {
      informar(mensagem(e));
      ocupar(false);
    }
  }
  return <Modal saindo={false} tituloId="assinatura" onClose={() => { if (!ocupado) fechar(false); }}>
    <form className="editor" onSubmit={salvar}>
      <h2 id="assinatura">Assinatura · {usuario.nome}</h2>
      {usuario.ultimoPagamentoEm && <p>Último pagamento em {brasileira(hojeSP(new Date(usuario.ultimoPagamentoEm)))}</p>}
      <CamposAssinatura atual={usuario} />
      {erro && <p role="alert">{erro}</p>}
      <div className="acoes justify-end">
        <button className="neutro" type="button" disabled={ocupado} onClick={() => fechar(false)}>Cancelar</button>
        <button className="primario" disabled={ocupado}>Salvar assinatura</button>
      </div>
    </form>
  </Modal>;
}

export function Cobranca({ usuario: u }: { usuario: Usuario }) {
  const situacao = u.situacaoCobranca;
  const dias = u.proximoVencimento && (Date.parse(u.proximoVencimento) - Date.parse(hojeSP())) / 86400000;
  return <div className="space-y-1 min-w-0 text-sm">
    <span>{planos[u.plano]}{u.plano !== "ISENTO" && " · " + moeda.format(u.valorMensal)}</span>
    {situacao !== "ISENTO" && <p><span className={"status " + situacao}>
      {situacao === "VENCE_EM_BREVE" ? (dias ? "Vence em " + dias + "d" : "Vence hoje") : situacoes[situacao]}
      {u.proximoVencimento && situacao === "EM_DIA" && " · " + brasileira(u.proximoVencimento).slice(0, 5)}
    </span></p>}
  </div>;
}

export function ResumoCobranca({ lista }: { lista: Usuario[] }) {
  const pagos = lista.filter(u => u.papel === "PROFESSOR" && u.ativo && u.plano !== "ISENTO");
  const centavos = pagos.reduce((soma, u) => soma + Math.round(u.valorMensal * 100), 0);
  return <section className="cartao acoes justify-between" aria-label="Cobrança de professores ativos">
    <span>MRR estimado <strong>{moeda.format(centavos / 100)}</strong></span>
    {(["EM_DIA", "VENCE_EM_BREVE", "EM_ATRASO"] as const).map(s =>
      <span key={s}>{situacoes[s]} <strong>{pagos.filter(u => u.situacaoCobranca === s).length}</strong></span>)}
  </section>;
}

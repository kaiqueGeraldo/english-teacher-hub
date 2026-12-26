import { useEffect, useRef, useState, type FormEvent } from "react";
import { brasileira, deslocar, diaISO, dias, domingo } from "@/lib/datas";
import { enviar } from "@/services/agenda";
import { ErroApi, mensagem } from "@/services/api";
import type { Operacao, Painel, Pedido } from "@/types/agenda";
import { Disponibilidade, Horas, proposta } from "./Disponibilidade";

type Props = {
  op: Operacao; painel: Painel; fechar: (data?: string) => void; atualizar: () => Promise<boolean>;
};
const titulos = {
  avulsa: "Aula avulsa", fixa: "Novo horário fixo", grade: "Disponibilidade semanal",
  remarcar: "Remarcar aula", cancelar: "Cancelar aula", alterar: "Alterar horário fixo", encerrar: "Encerrar horário fixo",
};

export function EditorAgenda({ op, painel, fechar, atualizar }: Props) {
  const janela = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const el = janela.current!;
    el.showModal();
    return () => el.close();
  }, []);

  const { semana, alunos, regras } = painel;
  const aula = op.tipo === "aula" ? op.aula : null;
  const regra = op.tipo === "regra" ? op.regra : regras.find(r => r.id === aula?.recorrenciaId);
  const [modo, setModo] = useState<keyof typeof titulos>(
    op.tipo === "grade" ? "grade" : op.tipo === "regra" ? "alterar" :
    op.tipo === "aula" ? "remarcar" : op.fixa ? "fixa" : "avulsa");
  const [grade, setGrade] = useState(op.tipo === "grade" ? op.grade : proposta(semana.inicio));
  const [alunoId, setAluno] = useState("");
  const [data, setData] = useState(op.tipo === "nova" ? op.data : aula?.data ?? semana.hoje);
  const [dia, setDia] = useState(regra?.diaSemana ?? diaISO(data));
  const [ate, setAte] = useState("");
  const minimo = deslocar(regra && regra.desde > semana.hoje ? regra.desde : semana.hoje, 1);
  const [corte, setCorte] = useState(aula && aula.data > minimo ? aula.data : minimo);
  const base = op.tipo === "nova" ? op.horario : aula ?? regra ?? grade;
  const [horario, setHorario] = useState({ inicio: base.inicio, fim: base.fim });
  const [erro, setErro] = useState<ErroApi>();
  const [ocupado, setOcupado] = useState(false);
  const [revisado, setRevisado] = useState(false);
  const [permitir, setPermitir] = useState(false);
  const pontual = modo === "remarcar" || modo === "avulsa";
  const fixo = modo === "fixa" || modo === "alterar";
  const antigo = erro?.codigo === "VERSAO_DESATUALIZADA";
  const excecao = pontual && erro?.status === 409 && erro.codigo === "INDISPONIVEL"
    && !erro.conflitos?.some(c => c.motivo === "FORA_DOS_LIMITES");

  function limpar() {
    setPermitir(false);
    if (!antigo) setErro(undefined);
  }

  function pedido(): Pedido {
    const destino = { ...horario, data, permitirForaDaGrade: !!excecao && permitir };
    switch (modo) {
      case "grade": {
        const { id, ...dados } = grade;
        return { rota: id ? `grades/${id}` : "grades", dados };
      }
      case "avulsa": return { rota: "sessoes", dados: { ...destino, alunoId } };
      case "fixa": return { rota: "recorrencias", dados: {
        ...horario, alunoId, diaSemana: dia, desde: data, ateExclusivo: ate || null,
      } };
      case "cancelar": return { rota: `sessoes/${aula!.ref}/cancelamento`, dados: {} };
      case "remarcar": return { rota: `sessoes/${aula!.ref}/remarcacao`, dados: destino };
      case "alterar": return { rota: `recorrencias/${regra!.id}/alteracoes`,
        dados: { ...horario, diaSemana: dia, efetivaEm: corte } };
      case "encerrar": return { rota: `recorrencias/${regra!.id}/encerramento`, dados: { efetivaEm: corte } };
    }
  }

  async function salvar(e: FormEvent) {
    e.preventDefault();
    if (ocupado || antigo) return;
    setOcupado(true);
    try {
      await enviar(pedido(), semana.revisao);
      fechar(modo === "grade" ? grade.vigenteDesde : modo === "cancelar" ? semana.inicio :
        modo === "alterar" || modo === "encerrar" ? corte : data);
    } catch (e) {
      setErro(e instanceof ErroApi ? e : new ErroApi("REDE", mensagem(e)));
      setRevisado(false);
      setPermitir(false);
    } finally { setOcupado(false); }
  }

  async function revisar() {
    setOcupado(true);
    if (await atualizar()) {
      setRevisado(true);
      setErro(undefined);
      setPermitir(false);
    } else setErro(new ErroApi("VERSAO_DESATUALIZADA", "Falha ao atualizar. Tente novamente."));
    setOcupado(false);
  }

  const escolha = (valor: keyof typeof titulos, texto: string) =>
    <button type="button" className={modo === valor ? "primario" : "neutro"} aria-pressed={modo === valor}
      onClick={() => { limpar(); setModo(valor); }}>{texto}</button>;

  return <dialog ref={janela} aria-labelledby="editor-titulo" onCancel={e => {
    e.preventDefault();
    if (!ocupado) fechar();
  }}>
    <form onSubmit={salvar}>
      <fieldset disabled={ocupado} className="editor">
        <div className="acoes justify-between">
          <h2 id="editor-titulo">{titulos[modo]}</h2>
          <button type="button" className="neutro" onClick={() => fechar()}>Fechar</button>
        </div>
        {aula && <>
          <p><strong>{aula.nome}</strong> · {brasileira(aula.data)} · {aula.inicio} – {aula.fim}</p>
          <strong>Só esta aula</strong>
          <div className="acoes">{escolha("remarcar", "Remarcar")}{escolha("cancelar", "Cancelar aula")}</div>
        </>}
        {regra && <>
          <strong>Horário fixo · {dias[regra.diaSemana % 7]} · {regra.inicio} – {regra.fim}</strong>
          <div className="acoes">{escolha("alterar", "Alterar horário fixo a partir de…")}
            {escolha("encerrar", "Encerrar fixo")}</div>
        </>}
        {op.tipo === "nova" && <>
          <div className="acoes">{escolha("avulsa", "Avulsa")}{escolha("fixa", "Toda semana")}</div>
          <label>Aluno<select value={alunoId} required onChange={e => { limpar(); setAluno(e.target.value); }}>
            <option value="">Selecione um aluno ativo</option>
            {alunos.map(a => <option key={a.id} value={a.id}>{a.nome}</option>)}
          </select></label>
          {!alunos.length && <p>Cadastre ou ative um aluno antes de agendar.</p>}
        </>}
        {modo === "grade" && <Disponibilidade grade={grade} mudar={setGrade} inicial={!painel.grades.length}
          minimo={deslocar(domingo(semana.hoje), painel.grades.length ? 7 : 0)} />}
        {(pontual || modo === "fixa") && <label>{modo === "fixa" ? "Válido desde" : "Data"}
          <input type="date" required min={modo === "remarcar" ? semana.hoje : undefined} value={data}
            onChange={e => { limpar(); setData(e.target.value); }} /></label>}
        {modo === "fixa" && <label>Fim exclusivo (opcional)
          <input type="date" value={ate} onChange={e => setAte(e.target.value)} /></label>}
        {(modo === "alterar" || modo === "encerrar") && <label>A partir de
          <input type="date" min={minimo} value={corte} required onChange={e => setCorte(e.target.value)} /></label>}
        {fixo && <label>Dia da semana<select value={dia} onChange={e => setDia(Number(e.target.value))}>
          {dias.map((d, i) => <option key={d} value={i || 7}>{d}</option>)}
        </select></label>}
        {(pontual || fixo) && <Horas valor={horario} mudar={h => { limpar(); setHorario(h); }} />}
        {modo === "cancelar" && <p>O horário será liberado apenas nesta data.</p>}
        {modo === "encerrar" && <p>As aulas deste fixo deixam de ser geradas a partir da data escolhida.</p>}
        {erro && <div role="alert">{erro.message}
          {erro.conflitos?.map(c => <p key={c.data + c.inicio}>{brasileira(c.data)} · {c.inicio} – {c.fim}</p>)}
          {(erro.status === 409 || antigo) && <button type="button" className="neutro" onClick={revisar}>
            Atualizar agenda sem perder os dados</button>}
        </div>}
        {excecao && <label className="flex items-center"><input className="w-auto" type="checkbox" required
          checked={permitir} onChange={e => setPermitir(e.target.checked)} />
          Confirmo o uso de intervalo ou horário bloqueado só para esta aula.</label>}
        {revisado && <p role="status">Agenda atualizada. Confira os dados antes de confirmar novamente.</p>}
        <button className={modo === "cancelar" || modo === "encerrar" ? "perigo" : "primario"}
          disabled={antigo || (excecao && !permitir)} type="submit">
          {modo === "cancelar" ? "Confirmar cancelamento" : modo === "encerrar" ? "Confirmar encerramento" : "Salvar"}
        </button>
      </fieldset>
    </form>
  </dialog>;
}

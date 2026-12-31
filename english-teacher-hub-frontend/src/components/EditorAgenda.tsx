import { CampoTexto } from "./CampoTexto";
import { useRelogioSP } from "@/hooks/useRelogioSP";
import { useSaida } from "@/hooks/useSaida";
import { Drawer, Modal } from "./Modal";
import { useConfirm } from "./ConfirmModalProvider";
import { useEffect, useState, type FormEvent } from "react";
import { brasileira, deslocar, diaISO, dias, domingo, hojeSP } from "@/lib/datas";
import Link from "next/link";
import { Acompanhamento, Origens } from "./Acompanhamento";
import { consultarAula, enviar, excluirGrade } from "@/services/agenda";
import { ErroApi, mensagem } from "@/services/api";
import { categorias, type HorarioFixo, type Detalhe, type Operacao, type Painel, type Pedido } from "@/types/agenda";
import { Disponibilidade, Horas, proposta } from "./Disponibilidade";

type Props = {
  op: Operacao; painel: Painel; fechar: (data?: string) => void; atualizar: () => Promise<boolean>;
};
const titulos = {
  planejar: "Planejamento", registrar: "Registro da aula",
  avulsa: "Aula avulsa", fixa: "Novo horário fixo", grade: "Disponibilidade",
  remarcar: "Remarcar aula", cancelar: "Cancelar aula", alterar: "Alterar horário fixo", encerrar: "Encerrar horário fixo",
};

export function EditorAgenda({ op, painel, fechar: concluir, atualizar }: Props) {
  const confirmar = useConfirm();
  const { saindo, fechar } = useSaida(concluir, op.tipo === "aula" ? 160 : 140);
  const { semana, alunos, regras } = painel;
  const aula = op.tipo === "aula" ? op.aula : null;
  const regra = op.tipo === "regra" ? op.regra : regras.find(r => r.id === aula?.recorrenciaId);
  const [modo, setModo] = useState<keyof typeof titulos>(
    op.tipo === "grade" ? "grade" : op.tipo === "regra" ? "alterar" :
    op.tipo === "aula" ? (op.aula.status === "REALIZADA" ? "registrar" : op.modo ?? (op.aula.pendente ? "registrar" : "planejar")) : op.fixa ? "fixa" : "avulsa");
  const [grade, setGrade] = useState(op.tipo === "grade" ? op.grade : proposta(semana.inicio));
  const [alunoId, setAluno] = useState("");
  const [data, setData] = useState(op.tipo === "nova" ? op.data : hojeSP());
  const [dia, setDia] = useState(regra?.diaSemana ?? diaISO(data));
  const [ate, setAte] = useState("");
  const { hoje, horaAtual } = useRelogioSP();
  const inicioRegra = regra && regra.desde > semana.hoje ? regra.desde : semana.hoje;
  const hojeAntesDaAula = regra && regra.diaSemana === diaISO(semana.hoje) && regra.inicio > horaAtual;
  const minimoEncerrar = inicioRegra > semana.hoje || hojeAntesDaAula ? inicioRegra : deslocar(semana.hoje, 1);
  const minimo = modo === "encerrar" ? minimoEncerrar : deslocar(inicioRegra, 1);
  const [alteracao, setAlteracao] = useState<string>();
  const [encerramento, setEncerramento] = useState<string>();
  const corte = (modo === "encerrar" ? encerramento : alteracao) ?? (aula && aula.data >= minimo ? aula.data : minimo);
  const setCorte = modo === "encerrar" ? setEncerramento : setAlteracao;
  const base = op.tipo === "nova" ? op.horario : aula ?? regra ?? grade;
  const [horario, setHorario] = useState({ inicio: base.inicio, fim: base.fim });
  const [extras, setExtras] = useState<HorarioFixo[]>([]);
  const [erro, setErro] = useState<ErroApi>();
  const [ocupado, setOcupado] = useState(false);
  const [revisado, setRevisado] = useState(false);
  const [permitir, setPermitir] = useState(false);
  const [leitura, setLeitura] = useState<{ revisao: number; sessao: Detalhe }>();
  const detalhe = leitura?.sessao;
  const aguardando = !!aula && leitura?.revisao !== semana.revisao;
  const ref = aula?.ref;
  useEffect(() => {
    if (!ref) return;
    const controle = new AbortController();
    consultarAula(ref, controle.signal).then(res => {
      if (controle.signal.aborted) return;
      if (res.revisao !== semana.revisao) {
        setErro(new ErroApi("VERSAO_DESATUALIZADA", "A aula mudou. Feche e atualize a agenda."));
      } else if (res.sessao.status !== aula?.status) {
        setErro(new ErroApi("VERSAO_DESATUALIZADA", "O estado da aula mudou. Feche e abra novamente a aula."));
      } else setLeitura(res);
    }).catch(e => {
      if (!controle.signal.aborted) setErro(new ErroApi("LEITURA", mensagem(e)));
    });
    return () => controle.abort();
  }, [ref, aula?.status, semana.revisao]);
  const acompanhamento = modo === "planejar" || modo === "registrar";
  const agendada = (detalhe ?? aula)?.status === "AGENDADA";
  const futura = modo === "registrar" && agendada && aula &&
    (aula.data > hoje || (aula.data === hoje && aula.inicio > horaAtual));
  const pontual = modo === "remarcar" || modo === "avulsa";
  const primeiro = { ...horario, diaSemana: dia };
  const horarios = [primeiro, ...extras];
  function atualizarHorarios([base, ...outros]: HorarioFixo[]) {
    limpar();
    setDia(base.diaSemana);
    setHorario({ inicio: base.inicio, fim: base.fim });
    setExtras(outros);
  }
  const antigo = erro?.codigo === "VERSAO_DESATUALIZADA";
  const excecao = pontual && erro?.status === 409 && erro.codigo === "INDISPONIVEL"
    && !erro.conflitos?.some(c => c.motivo === "FORA_DOS_LIMITES");

  function limpar() {
    setPermitir(false);
    if (!antigo) setErro(undefined);
  }

  function pedido(form: FormData): Pedido {
    const campo = (nome: string) => String(form.get(nome) ?? "").trim();
    const motivo = campo("motivo") || undefined;
    const destino = { ...horario, data, permitirForaDaGrade: !!excecao && permitir };
    switch (modo) {
      case "planejar": return { rota: `sessoes/${aula!.ref}/planejamento`, dados: {
        tema: campo("tema"), materiais: campo("materiais") || null, tarefa: campo("tarefa") || null,
      } };
      case "registrar": return { rota: `sessoes/${aula!.ref}/registro`, dados: {
        resumo: campo("resumo"), avancos: campo("avancos") || null, dificuldades: campo("dificuldades") || null,
        categorias: categorias.filter(c => form.getAll("categorias").includes(c)),
      } };
      case "grade": {
        const { id, ...dados } = grade;
        return { rota: id ? `grades/${id}` : "grades", dados };
      }
      case "avulsa": return { rota: "sessoes", dados: { ...destino, alunoId } };
      case "fixa": return { rota: "recorrencias/lote", dados: {
        alunoId, itens: horarios, desde: data, ateExclusivo: ate ? deslocar(ate, 1) : null,
      } };
      case "cancelar": return { rota: `sessoes/${aula!.ref}/cancelamento`, dados: { motivo } };
      case "remarcar": return { rota: `sessoes/${aula!.ref}/remarcacao`, dados: { ...destino, motivo } };
      case "alterar": return { rota: `recorrencias/${regra!.id}/alteracoes`,
        dados: { ...horario, diaSemana: dia, efetivaEm: corte } };
      case "encerrar": return { rota: `recorrencias/${regra!.id}/encerramento`, dados: { efetivaEm: corte } };
    }
  }

  async function excluir(id: string) {
    if (ocupado || antigo) return;
    setOcupado(true);
    try {
      await excluirGrade(id, semana.revisao);
      fechar(semana.inicio);
    } catch (e) {
      setErro(e instanceof ErroApi ? e : new ErroApi("REDE", mensagem(e)));
      setRevisado(false);
    } finally { setOcupado(false); }
  }

  async function salvar(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (ocupado || antigo || futura || aguardando || saindo) return;
    const requisicao = pedido(new FormData(e.currentTarget));
    if (modo === "cancelar" || modo === "encerrar") {
      const cancelar = modo === "cancelar";
      if (!await confirmar({
        title: cancelar ? "Cancelar aula?" : "Encerrar horário fixo?",
        description: cancelar ? "O horário será liberado apenas nesta data." :
          "As aulas futuras deste fixo sem planejamento serão removidas da agenda a partir de " + brasileira(corte) + ".",
        cancelLabel: "Voltar", confirmLabel: cancelar ? "Confirmar cancelamento" : "Confirmar encerramento",
        variant: "danger",
      })) return;
    }
    setOcupado(true);
    try {
      await enviar(requisicao, semana.revisao);
      fechar(acompanhamento ? aula!.data : modo === "grade" ? grade.vigenteDesde : modo === "cancelar" ? semana.inicio :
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
    } else setErro(new ErroApi("VERSAO_DESATUALIZADA", "Falha ao atualizar. Feche e atualize a agenda."));
    setOcupado(false);
  }

  const escolha = (valor: keyof typeof titulos, texto: string) =>
    <button type="button" className={modo === valor ? "primario" : "neutro"} aria-pressed={modo === valor}
      onClick={() => { limpar(); setModo(valor); }}>{texto}</button>;

  const Janela = aula ? Drawer : Modal;
  return <Janela tituloId="editor-titulo" saindo={saindo} onClose={() => { if (!ocupado) fechar(); }}>
    <form onSubmit={salvar}>
      <fieldset disabled={ocupado} className="editor">
        <div className="acoes justify-between">
          <h2 key={modo} className="entrada" id="editor-titulo">{titulos[modo]}</h2>
          {aula?.status === "REALIZADA" && <span className="status ATIVO">Realizada</span>}
          <button type="button" className="neutro" onClick={() => fechar()}>Fechar</button>
        </div>
        {aula && <>
          <p><strong>{aula.nome}</strong> · {brasileira(aula.data)} · {aula.inicio} – {aula.fim}</p>
          <Origens aula={detalhe ?? aula} />
          <Link href={"/alunos/" + aula.alunoId} className="underline">Perfil do aluno</Link>
          {agendada && <strong>Só esta aula</strong>}
          <div className="acoes">
            {agendada && escolha("planejar", "Planejar")}
            {agendada && escolha("registrar", "Registrar aula")}
            {agendada && escolha("remarcar", "Remarcar")}
            {agendada && escolha("cancelar", "Cancelar aula")}
          </div>
        </>}
        {regra && (!aula || agendada) && <>
          <strong>Horário fixo · {dias[regra.diaSemana % 7]} · {regra.inicio} – {regra.fim}</strong>
          <div className="acoes">{escolha("alterar", "Alterar horário fixo a partir de…")}
            {escolha("encerrar", "Encerrar fixo")}</div>
        </>}
        {detalhe && <Acompanhamento aula={detalhe} modo={modo} />}
        {acompanhamento && !detalhe && !erro && <p role="status">Carregando aula…</p>}
        {futura && <p className="muted">Disponível a partir das {aula.inicio} de {brasileira(aula.data).slice(0, 5)} (São Paulo).</p>}
        {op.tipo === "nova" && <>
          <div className="acoes">{escolha("avulsa", "Avulsa")}{escolha("fixa", "Toda semana")}</div>
          <label>Aluno<select value={alunoId} required onChange={e => { limpar(); setAluno(e.target.value); }}>
            <option value="">Selecione um aluno ativo</option>
            {alunos.map(a => <option key={a.id} value={a.id}>{a.nome}</option>)}
          </select></label>
          {!alunos.length && <p>Cadastre ou ative um aluno antes de agendar.</p>}
        </>}
        {op.tipo === "grade" && <Disponibilidade grade={grade} mudar={valor => { limpar(); setGrade(valor); }}
          grades={painel.grades} atual={domingo(semana.hoje)} excluir={excluir} desatualizada={antigo} />}
        {(pontual || modo === "fixa") && <label>{modo === "fixa" ? "Válido desde" : "Data"}
          <input type="date" required min={modo === "remarcar" ? semana.hoje : undefined} value={data}
            onChange={e => { limpar(); setData(e.target.value); if (e.target.value && !extras.length) setDia(diaISO(e.target.value)); }} /></label>}
        {modo === "fixa" && <label>Último dia de aula (opcional)
          <input type="date" min={data} value={ate} onChange={e => setAte(e.target.value)} /></label>}
        {(modo === "alterar" || modo === "encerrar") && <label>A partir de
          <input type="date" min={minimo} max={regra?.ateExclusivo ? deslocar(regra.ateExclusivo, -1) : undefined}
            value={corte} required onChange={e => { limpar(); setCorte(e.target.value); }} /></label>}
        {modo === "alterar" && <label>Dia da semana<select value={dia} onChange={e => setDia(Number(e.target.value))}>
          {dias.map((d, i) => <option key={d} value={i || 7}>{d}</option>)}
        </select></label>}
        {(pontual || modo === "alterar") && <Horas aula valor={horario} mudar={h => { limpar(); setHorario(h); }} />}
        {modo === "fixa" && <>
          {horarios.map((item, i) => <fieldset className="cartao" key={i}>
            <legend className="px-1 text-sm font-semibold">Horário {i + 1}</legend>
            <div className="grid gap-2 sm:grid-cols-[1fr_2fr_auto] items-end">
              <label>Dia da semana<select value={item.diaSemana} onChange={e =>
                atualizarHorarios(horarios.map((v, j) => j === i ? { ...v, diaSemana: Number(e.target.value) } : v))}>
                {dias.map((d, n) => <option key={d} value={n || 7}>{d}</option>)}
              </select></label>
              <Horas aula valor={item} mudar={h =>
                atualizarHorarios(horarios.map((v, j) => j === i ? { ...v, ...h } : v))} />
              {extras.length > 0 && <button type="button" className="icone excluir justify-self-end"
                aria-label={"Remover horário " + (i + 1)} title="Remover horário"
                onClick={() => atualizarHorarios(horarios.filter((_, j) => j !== i))}>×</button>}
            </div>
          </fieldset>)}
          <button type="button" className="neutro" disabled={extras.length >= 6} onClick={() => {
            limpar();
            const anterior = extras.at(-1) ?? primeiro;
            setExtras([...extras, { ...anterior, diaSemana: anterior.diaSemana % 7 + 1 }]);
          }}>+ Adicionar dia e horário</button>
        </>}
        {modo === "cancelar" && <p>O horário será liberado apenas nesta data.</p>}
        {modo === "cancelar" && detalhe?.planejamento &&
          <p role="status">Esta aula possui planejamento salvo. Se quiser mover para outro horário mantendo o plano, use Remarcar.</p>}
        {(modo === "cancelar" || modo === "remarcar") &&
          <CampoTexto key={modo} titulo="Motivo (opcional)" nome="motivo" />}
        {modo === "encerrar" && <p>O encerramento inclui a data escolhida. Aulas anteriores ficam no histórico.</p>}
        {erro && <div role="alert">{erro.codigo === "PLANO_PENDENTE"
          ? "Há uma aula com planejamento. Abra a aula indicada e remarque para manter o plano ou cancele a aula. Depois, tente novamente."
          : erro.message}
          {erro.conflitos?.map((c, i) => <p key={i}>{brasileira(c.data)} · {c.inicio} – {c.fim}</p>)}
          {!antigo && (erro.status === 409 || (modo === "fixa" && erro.status === 422)) && <p>Nada foi salvo. Confira os dados e tente novamente.</p>}
          {erro.status === 409 && antigo && <button type="button" className="neutro" onClick={revisar}>
            Atualizar agenda sem perder os dados</button>}
        </div>}
        {excecao && <label className="flex items-center"><input className="w-auto" type="checkbox" required
          checked={permitir} onChange={e => setPermitir(e.target.checked)} />
          Confirmo o uso de intervalo ou horário bloqueado só para esta aula.</label>}
        {revisado && <p role="status">Agenda atualizada. Confira os dados antes de confirmar novamente.</p>}
        <button className={modo === "cancelar" || modo === "encerrar" ? "perigo" : "primario"}
          disabled={antigo || !!futura || aguardando || (acompanhamento && (!detalhe || (modo === "planejar" && !agendada))) || (excecao && !permitir)} type="submit">
          {modo === "planejar" ? "Salvar planejamento" : modo === "registrar" ?
            (futura ? "Aula ainda não iniciada" : agendada ? "Concluir aula" : "Salvar correção") : modo === "cancelar" ? "Revisar cancelamento" : modo === "encerrar" ? "Revisar encerramento" : "Salvar"}
        </button>
      </fieldset>
    </form>
  </Janela>;
}

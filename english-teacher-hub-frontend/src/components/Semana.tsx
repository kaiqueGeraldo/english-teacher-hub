import { useEffect, useState } from "react";
import { brasileira, hojeSP, dias, horas, indice, umaHora } from "@/lib/datas";
import type { Operacao, Semana } from "@/types/agenda";

const relogio = new Intl.DateTimeFormat("pt-BR", {
  timeZone: "America/Sao_Paulo", hour: "2-digit", minute: "2-digit", hourCycle: "h23",
});

const estados = { BLOQUEADO: "Bloqueado", LIVRE: "Livre", INTERVALO: "Intervalo" };

export function QuadroSemana({ semana, abrir }: { semana: Semana; abrir: (op: Operacao) => void }) {
  const [agora, atualizar] = useState(() => new Date());
  useEffect(() => {
    const timer = setInterval(() => atualizar(new Date()), 15000);
    return () => clearInterval(timer);
  }, []);
  const hoje = hojeSP(agora);
  const horaAtual = relogio.format(agora);
  if (!semana.grade) return null;
  const inicio = indice(semana.grade.inicio);
  const linhas = horas.slice(inicio, indice(semana.grade.fim));
  return <div className="rolagem" tabIndex={0} aria-label="Grade semanal" role="region">
    <div className="semana" style={{ gridTemplateRows: `56px repeat(${linhas.length}, 42px)` }}>
      <div className="cab hora">Hora</div>
      {semana.dias.map(({ data }, i) =>
        <div key={data} className="cab" aria-current={data === hoje ? "date" : undefined}
          style={{ gridColumn: i + 2, gridRow: 1 }}>
          <span>{dias[i]}</span><strong>{brasileira(data).slice(0, 5)}</strong>
        </div>)}
      {linhas.map((hora, i) => <div key={hora} className="hora" style={{ gridRow: i + 2 }}>{hora}</div>)}
      {semana.dias.map(({ data, blocos }, i) => blocos.map(({ inicio: de, fim, tipo, sessao }) => {
        const passado = tipo === "LIVRE" && (data < hoje || (data === hoje && de <= horaAtual));
        const faixa = de + " – " + fim;
        const nome = sessao ? sessao.nome : estados[tipo];
        const feita = sessao?.status === "REALIZADA";
        const curta = indice(fim) - indice(de) === 1;
        const status = feita ? "✓ Concluída" : sessao?.pendente ? "Pendente" : sessao?.temPlanejamento ? "Planejada" : "";
        const mudou = sessao?.remarcacoesCount;
        const selo = mudou ? "↻ " + (mudou > 1 ? mudou + "x" : "Remarcada") : "";
        const info = [nome, passado && 'horário passado', brasileira(data), faixa, status, selo].filter(Boolean).join(", ");
        return <button key={data + de} className={["bloco", tipo, passado && "passado", curta && "curta", feita && "feita", sessao?.pendente && "pendente"].filter(Boolean).join(" ")}
          title={info} aria-label={info}
          style={{ gridColumn: i + 2, gridRow: `${indice(de) - inicio + 2} / span ${indice(fim) - indice(de)}`,
            ...(sessao && { borderLeftColor: sessao.cor, backgroundColor: sessao.cor + (feita ? "14" : "33") }) }}
          onClick={() => abrir(sessao ? { tipo: "aula", aula: sessao }
            : { tipo: "nova", data, horario: umaHora(de), fixa: false })}>
          {sessao ? <><strong>{nome}</strong><span>{faixa}</span>
            <small>{curta && status ? (feita ? "✓" : sessao.pendente ? "!" : "✎") : status}
              {mudou ? (curta ? " ↻" + mudou : "  " + selo) : ""}</small></> : nome}
        </button>;
      }))}
    </div>
  </div>;
}

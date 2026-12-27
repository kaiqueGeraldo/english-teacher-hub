import { useEffect, useState } from "react";
import { hojeSP } from "@/lib/datas";

const relogio = new Intl.DateTimeFormat("pt-BR", {
  timeZone: "America/Sao_Paulo", hour: "2-digit", minute: "2-digit", hourCycle: "h23",
});

export function useRelogioSP() {
  const [agora, atualizar] = useState(() => new Date());
  useEffect(() => {
    function sincronizar() {
      atualizar(new Date());
      timer = setTimeout(sincronizar, 60000 - Date.now() % 60000);
    }
    let timer = setTimeout(sincronizar, 60000 - Date.now() % 60000);
    return () => clearTimeout(timer);
  }, []);
  return { hoje: hojeSP(agora), horaAtual: relogio.format(agora) };
}

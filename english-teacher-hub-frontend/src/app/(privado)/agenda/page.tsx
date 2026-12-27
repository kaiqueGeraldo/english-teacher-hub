import { Agenda } from "@/screens/Agenda";

export default async function PaginaAgenda({ searchParams }: {
  searchParams: Promise<{ data?: string; aula?: string; nova?: string; modo?: string }>;
}) {
  const { data, aula, nova, modo } = await searchParams;
  const valida = typeof data === "string" && /^\d{4}-\d{2}-\d{2}$/.test(data) && Number.isFinite(Date.parse(data));
  return <Agenda key={[data, aula, nova, modo].join("/")} nova={nova === "1"}
    modo={modo === "registrar" || modo === "planejar" ? modo : undefined} dataInicial={valida ? data : undefined} referencia={aula} />;
}

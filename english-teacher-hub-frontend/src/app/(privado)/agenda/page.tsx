import { Agenda } from "@/screens/Agenda";

export default async function PaginaAgenda({ searchParams }: {
  searchParams: Promise<{ data?: string; aula?: string }>;
}) {
  const { data, aula } = await searchParams;
  const valida = typeof data === "string" && /^\d{4}-\d{2}-\d{2}$/.test(data) && Number.isFinite(Date.parse(data));
  return <Agenda key={data + "/" + aula} dataInicial={valida ? data : undefined} referencia={aula} />;
}

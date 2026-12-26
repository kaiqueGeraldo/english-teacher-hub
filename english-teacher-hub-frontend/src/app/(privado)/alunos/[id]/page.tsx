import { PerfilAluno } from "@/screens/PerfilAluno";

export default async function Pagina({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return <PerfilAluno key={id} id={id} />;
}

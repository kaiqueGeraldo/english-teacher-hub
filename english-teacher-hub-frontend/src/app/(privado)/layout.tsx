import { headers } from "next/headers";
import { redirect } from "next/navigation";
import { AreaPrivada } from "@/components/AreaPrivada";
import { identidade } from "@/lib/sessao";
import { lerSuporte } from "@/lib/suporte.server";

export default async function Privado({ children }: { children: React.ReactNode }) {
  const valor = (await headers()).get("x-hub-conta");
  if (!valor) redirect("/login");
  const conta = identidade(JSON.parse(decodeURIComponent(valor)));
  const suporte = conta.papel === "PROFESSOR" && !conta.precisaTrocarSenha ? lerSuporte() : undefined;
  return <AreaPrivada conta={conta} suporte={suporte}>{children}</AreaPrivada>;
}

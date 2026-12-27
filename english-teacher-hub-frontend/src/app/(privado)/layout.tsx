import { headers } from "next/headers";
import { redirect } from "next/navigation";
import { AreaPrivada } from "@/components/AreaPrivada";
import { identidade } from "@/lib/sessao";

export default async function Privado({ children }: { children: React.ReactNode }) {
  const valor = (await headers()).get("x-hub-conta");
  if (!valor) redirect("/login");
  return <AreaPrivada conta={identidade(JSON.parse(decodeURIComponent(valor)))}>{children}</AreaPrivada>;
}

import { isPossiblePhoneNumber } from "libphonenumber-js/max";
import { formatarTelefone } from "./telefone";

export function lerSuporte() {
  const numero = process.env.SUPPORT_WHATSAPP?.trim() ?? "";
  const email = process.env.SUPPORT_EMAIL?.trim() ?? "";
  return {
    nome: process.env.SUPPORT_CONTACT_NAME?.trim() || "Suporte Teacher Hub",
    horario: process.env.SUPPORT_HOURS?.trim(),
    whatsapp: /^[1-9]\d{7,14}$/.test(numero) && isPossiblePhoneNumber("+" + numero)
      ? { numero, formatado: formatarTelefone("+" + numero) } : undefined,
    email: /^[\w.+-]+@[\w-]+(?:\.[\w-]+)+$/.test(email) ? email : undefined,
  };
}

export type Suporte = ReturnType<typeof lerSuporte>;

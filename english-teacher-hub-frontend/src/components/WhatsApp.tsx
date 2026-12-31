import * as bandeiras from "country-flag-icons/react/3x2";
import { useState } from "react";
import { getCountries, getCountryCallingCode, parsePhoneNumberFromString, type CountryCode } from "libphonenumber-js/max";
import { telefone } from "@/lib/telefone";

const nomes = new Intl.DisplayNames("pt-BR", { type: "region" });
const paises = getCountries().map(id => ({ id, nome: nomes.of(id) ?? id, ddi: getCountryCallingCode(id) }))
  .sort((a, b) => a.nome.localeCompare(b.nome, "pt-BR"));

export function WhatsApp({ original, responsavel = false }: { original?: string | null; responsavel?: boolean }) {
  const titulo = responsavel ? "WhatsApp do responsável" : "WhatsApp";
  const ajuda = responsavel ? "ajuda-responsavel" : "ajuda-telefone";
  const [inicial] = useState(() => original ? parsePhoneNumberFromString(original, "BR") : undefined);
  const [pais, selecionar] = useState<CountryCode>(inicial?.country ?? "BR");
  const [valor, mudar] = useState(inicial?.formatNational() ?? original ?? "");
  const { e164 } = telefone(valor, pais);
  const Bandeira = bandeiras[pais];
  const invalido = !!valor && !e164;
  return <div className="col-span-full grid items-start gap-3 sm:grid-cols-2">
    <label>País do {titulo}<span className="flex gap-2 items-center min-w-0">
      <Bandeira aria-hidden="true" className="w-7 shrink-0 rounded-sm" />
      <select className="pais" value={pais} onChange={e => {
      selecionar(e.target.value as CountryCode);
      mudar("");
    }}>
      {paises.map(p => <option key={p.id} value={p.id}>{p.nome} (+{p.ddi})</option>)}
    </select></span></label>
    <div>
      <label>{titulo}<input name={responsavel ? "telefoneResponsavel" : "telefoneNacional"} type="tel" autoComplete="tel-national" maxLength={32}
        value={valor} aria-invalid={invalido} aria-describedby={ajuda}
        onChange={e => {
          const entrada = e.target.value;
          const internacional = entrada.startsWith("+") ? parsePhoneNumberFromString(entrada) : undefined;
          const codigo = internacional?.country ?? pais;
          const proximo = telefone(internacional?.formatNational() ?? entrada, codigo);
          if (proximo.excedeu) return;
          selecionar(codigo);
          mudar(proximo.texto === valor && entrada.length < valor.length
            ? telefone(entrada.replace(/\D/g, "").slice(0, -1), codigo).texto : proximo.texto);
        }} /></label>
      <small className="muted" id={ajuda}>{invalido ? "Confira o número e o país." :
        e164 ? "Número válido" : "Número nacional com código de área"}</small>
      <input type="hidden" name={responsavel ? "responsavelWhatsapp" : "whatsapp"} value={e164} />
    </div>
  </div>;
}

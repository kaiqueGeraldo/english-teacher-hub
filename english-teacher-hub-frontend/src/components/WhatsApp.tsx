import { useState } from "react";
import { getCountries, getCountryCallingCode, parsePhoneNumberFromString, type CountryCode } from "libphonenumber-js/max";
import { telefone } from "@/lib/telefone";

const nomes = new Intl.DisplayNames("pt-BR", { type: "region" });
const paises = getCountries().map(id => ({ id, nome: nomes.of(id) ?? id, ddi: getCountryCallingCode(id) }))
  .sort((a, b) => a.nome.localeCompare(b.nome, "pt-BR"));

export function WhatsApp({ original }: { original?: string | null }) {
  const [inicial] = useState(() => original ? parsePhoneNumberFromString(original, "BR") : undefined);
  const [pais, selecionar] = useState<CountryCode>(inicial?.country ?? "BR");
  const [valor, mudar] = useState(inicial?.formatNational() ?? original ?? "");
  const { e164 } = telefone(valor, pais);
  const invalido = !!valor && !e164;
  return <div className="col-span-full grid gap-3 sm:grid-cols-2">
    <label>País do WhatsApp<select value={pais} onChange={e => {
      selecionar(e.target.value as CountryCode);
      mudar("");
    }}>
      {paises.map(p => <option key={p.id} value={p.id}>{p.nome} (+{p.ddi})</option>)}
    </select></label>
    <div>
      <label>WhatsApp<input name="telefoneNacional" type="tel" autoComplete="tel-national" maxLength={32}
        value={valor} aria-invalid={invalido} aria-describedby="ajuda-telefone"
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
      <small className="muted" id="ajuda-telefone">{invalido ? "Confira o número e o país." :
        e164 ? "Número válido" : "Número nacional com código de área"}</small>
      <input type="hidden" name="whatsapp" value={e164} />
    </div>
  </div>;
}

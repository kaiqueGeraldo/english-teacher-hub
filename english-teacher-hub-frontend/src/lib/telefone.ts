import { AsYouType, parsePhoneNumberFromString, validatePhoneNumberLength, type CountryCode } from "libphonenumber-js/max";

export function formatarTelefone(valor: string) {
  const numero = parsePhoneNumberFromString(valor, { extract: false });
  if (!numero) return valor;
  return numero.country === "BR" ? "+55 " + numero.formatNational() : numero.formatInternational();
}

export function telefone(valor: string, pais: CountryCode) {
  const digitos = valor.replace(/\D/g, "");
  const mascara = new AsYouType(pais);
  const texto = mascara.input(digitos);
  const numero = mascara.getNumber();
  const excedeu = validatePhoneNumberLength(digitos, pais) === "TOO_LONG" || (numero?.number.length ?? 0) > 16;
  const valido = numero?.country === pais && numero.isValid() && /^\+[1-9]\d{7,14}$/.test(numero.number);
  return { texto, excedeu, e164: valido ? numero.number : "" };
}

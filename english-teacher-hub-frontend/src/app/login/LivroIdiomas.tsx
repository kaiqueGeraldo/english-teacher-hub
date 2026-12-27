import { BR, ES, FR, GB, IT } from "country-flag-icons/react/3x2";

const bandeiras = [
  { Bandeira: FR, x: 67, y: 222, raio: 21 },
  { Bandeira: BR, x: 97, y: 66, raio: 26 },
  { Bandeira: GB, x: 278, y: 43, raio: 30 },
  { Bandeira: ES, x: 473, y: 93, raio: 27 },
  { Bandeira: IT, x: 487, y: 244, raio: 22 },
];

export function LivroIdiomas() {
  return <svg viewBox="0 0 560 350" aria-hidden="true" focusable="false">
    <defs>
      <path id="brilho" d="M0-13Q1-1 11 0Q1 1 0 13Q-1 1-11 0Q-1-1 0-13" />
      <linearGradient id="papel">
        <stop stopColor="#fffdf4" />
        <stop offset=".8" stopColor="#fff8e6" />
        <stop offset="1" stopColor="#e4d7b9" />
      </linearGradient>
      <g id="pagina">
        <path d="M280 340Q239 325 140 325L115 246Q222 236 280 282" fill="#66bb99" />
        <path d="M280 334Q234 317 148 318L126 239Q214 225 280 279" fill="#e2d6bd" />
        <path d="M280 333Q230 310 154 310L135 233Q225 224 280 275" fill="#fffdf4" />
        <path d="M280 332Q220 302 163 301L144 226Q221 223 280 275" fill="#e7dcc5" />
        <path d="M280 331Q228 293 172 293L154 215Q227 216 280 270" fill="url(#papel)" />
        <path d="M182 238Q222 245 258 271M187 253Q223 259 248 277M191 268Q212 272 227 280"
          stroke="#c1b899" strokeWidth="3" strokeLinecap="round" fill="none" opacity=".65" />
      </g>
    </defs>

    <g fill="none" stroke="#9dd5bf" opacity=".65" strokeWidth="2" strokeDasharray="5 8" strokeLinecap="round">
      <path d="M255 268C151 247 61 201 97 66M269 238Q297 157 278 43M301 260Q502 170 473 93" />
      <path d="M153 292Q95 288 67 222M422 295Q468 288 487 244" />
    </g>
    {bandeiras.map(({ Bandeira, x, y, raio }) =>
      <g key={x} transform={`translate(${x} ${y})`}>
        <circle r={raio + 8} fill="white" opacity=".09" />
        <circle r={raio + 2} fill="white" />
        <clipPath id={`bandeira-${x}`}><circle r={raio} /></clipPath>
        <g clipPath={`url(#bandeira-${x})`}>
          <Bandeira x={-raio} y={-raio} width={2 * raio} height={2 * raio} preserveAspectRatio="xMidYMid slice" />
        </g>
      </g>
    )}

    <g fill="#ccf18a">
      <use href="#brilho" x="191" y="47" />
      <use href="#brilho" x="477" y="181" />
      <use href="#brilho" x="250" y="211" />
      <circle cx="32" cy="152" r="4" />
      <circle cx="392" cy="64" r="4" />
    </g>
    <g fill="#ffc4a8">
      <use href="#brilho" x="359" y="34" />
      <use href="#brilho" x="119" y="211" />
      <circle cx="317" cy="232" r="4" />
      <circle cx="529" cy="155" r="4" />
    </g>

    <g fill="#103f3b" fontSize="42" fontWeight="700" letterSpacing="-2" textAnchor="middle">
      <g transform="translate(190 135) rotate(-10)">
        <path fill="#ccf18a" d="M-45-42H45a42 42 0 0 1 42 42v36q0 6-6 6H-45a42 42 0 1 1 0-84" />
        <text y="14">Hello!</text>
      </g>
      <g transform="translate(355 158) rotate(10)">
        <path fill="#ffc4a8" d="M45-42H-45a42 42 0 0 0-42 42v36q0 6 6 6H45a42 42 0 1 0 0-84" />
        <text y="13">¡Hola!</text>
      </g>
    </g>
    <ellipse cx="280" cy="332" rx="170" ry="11" fill="#062d29" opacity=".5" />
    <use href="#pagina" />
    <use href="#pagina" transform="translate(560) scale(-1 1)" />
    <path d="M356 232l19-7-17 80-8-5-11 10z" fill="#ed9475" />
  </svg>;
}

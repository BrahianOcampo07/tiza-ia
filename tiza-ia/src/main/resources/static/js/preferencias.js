// Preferencias de la persona (apariencia y comportamiento). Se guardan solo en este navegador (localStorage):
// no son datos de la cuenta y no se envían al servidor.
const CLAVE = "tiza:preferencias";

export const POR_DEFECTO = Object.freeze({ tema: "sistema", texto: "normal", densidad: "comoda", envio: "enter", reducirMovimiento: false });

const VALIDOS = {
  tema: ["sistema", "claro", "oscuro"],
  texto: ["pequeno", "normal", "grande"],
  densidad: ["comoda", "compacta"],
  envio: ["enter", "ctrl"],
};

/** Preferencias guardadas, completadas con los valores por defecto y saneadas (un valor dañado se ignora). */
export function leerPreferencias() {
  let guardadas = {};
  try {
    guardadas = JSON.parse(localStorage.getItem(CLAVE) || "{}") ?? {};
  } catch (e) {
    guardadas = {};
  }
  const resultado = { ...POR_DEFECTO };
  for (const [campo, validos] of Object.entries(VALIDOS)) {
    if (validos.includes(guardadas[campo])) resultado[campo] = guardadas[campo];
  }
  if (typeof guardadas.reducirMovimiento === "boolean") resultado.reducirMovimiento = guardadas.reducirMovimiento;
  return resultado;
}

/** ¿Se debe mostrar el tema oscuro? «sistema» sigue la preferencia del dispositivo. */
export function temaOscuro(tema) {
  return tema === "oscuro" || (tema !== "claro" && window.matchMedia("(prefers-color-scheme: dark)").matches);
}

/** Refleja las preferencias en atributos de <html>, que el CSS usa para cambiar tamaños, densidad y animaciones. */
export function aplicarPreferencias(p) {
  const raiz = document.documentElement;
  for (const [atributo, valor, base] of [["texto", p.texto, "normal"], ["densidad", p.densidad, "comoda"]]) {
    if (valor === base) delete raiz.dataset[atributo];
    else raiz.dataset[atributo] = valor;
  }
  if (temaOscuro(p.tema)) raiz.dataset.tema = "oscuro";
  else delete raiz.dataset.tema;
  if (p.reducirMovimiento) raiz.dataset.movimiento = "reducido";
  else delete raiz.dataset.movimiento;
}

export function guardarPreferencias(p) {
  try {
    localStorage.setItem(CLAVE, JSON.stringify(p));
  } catch (e) {
    // sin almacenamiento: el cambio vale solo durante esta visita
  }
  aplicarPreferencias(p);
}

/** ¿Se pidió reducir el movimiento (por el sistema o por esta preferencia)? */
export function movimientoReducido() {
  return document.documentElement.dataset.movimiento === "reducido" || window.matchMedia("(prefers-reduced-motion: reduce)").matches;
}

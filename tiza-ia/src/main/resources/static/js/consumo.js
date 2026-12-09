const aviso = document.getElementById("aviso-tokens");
const texto = document.getElementById("aviso-tokens-texto");
const cerrar = document.getElementById("aviso-tokens-cerrar");
const numero = new Intl.NumberFormat("es-CO");
const formatoFecha = new Intl.DateTimeFormat("es-CO", { day: "numeric", month: "long" });

function claveOculto(consumo) {
  return `tiza:aviso-tokens:${consumo.renovacion}:${consumo.nivelAviso}`;
}

function estaOculto(consumo) {
  try {
    return localStorage.getItem(claveOculto(consumo)) === "1";
  } catch (e) {
    return false;
  }
}

function mensaje(consumo) {
  const renueva = formatoFecha.format(new Date(consumo.renovacion));
  if (consumo.nivelAviso >= 100) {
    return `Agotaste tus tokens de este ciclo. No puedes enviar consultas nuevas hasta el ${renueva}, pero tu historial sigue disponible.`;
  }
  const quedan = numero.format(consumo.disponible);
  return consumo.nivelAviso >= 95
    ? `Casi agotas tus tokens: te quedan ${quedan} (${consumo.porcentaje} % usado). Se renuevan el ${renueva}.`
    : `Ya usaste el ${consumo.porcentaje} % de tus tokens de este ciclo; te quedan ${quedan}. Se renuevan el ${renueva}.`;
}

function mostrar(consumo) {
  if (!aviso || consumo.nivelAviso < 80 || (consumo.nivelAviso < 100 && estaOculto(consumo))) {
    if (aviso) aviso.hidden = true;
    return;
  }
  texto.textContent = mensaje(consumo);
  texto.setAttribute("role", consumo.nivelAviso >= 95 ? "alert" : "status");
  cerrar.hidden = consumo.nivelAviso >= 100;
  aviso.hidden = false;
  aviso.dataset.nivel = String(consumo.nivelAviso);
  aviso.dataset.consumo = JSON.stringify({ renovacion: consumo.renovacion, nivelAviso: consumo.nivelAviso });
}

export async function actualizarConsumo() {
  if (!aviso) return;
  try {
    const respuesta = await fetch("/api/consumo", { headers: { Accept: "application/json" } });
    if (respuesta.ok) mostrar(await respuesta.json());
  } catch (e) {
    // sin conexión: no se muestra ningún aviso
  }
}

cerrar?.addEventListener("click", () => {
  try {
    localStorage.setItem(claveOculto(JSON.parse(aviso.dataset.consumo)), "1");
  } catch (e) {
    // si no se puede recordar, el aviso reaparece en la siguiente visita
  }
  aviso.hidden = true;
});

actualizarConsumo();

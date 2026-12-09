// Panel de la ventana de contexto de la conversación abierta.
// El panel se busca en cada uso: la vista de la conversación puede reemplazarse sin recargar la página.
const buscarPanel = () => document.getElementById("contexto");
const numero = new Intl.NumberFormat("es-CO");

function estadoDe({ porcentaje, umbralResumen, resumida }) {
  if (porcentaje >= umbralResumen) {
    return "Está casi llena: en el próximo envío se resumirán los mensajes más antiguos.";
  }
  if (resumida) {
    return "Los mensajes antiguos se envían resumidos. Tu historial sigue completo.";
  }
  return `Hay espacio. Al superar el ${umbralResumen} % se resumen los mensajes más antiguos.`;
}

export function mostrarContexto(contexto) {
  const panel = buscarPanel();
  if (!panel || !contexto) {
    return;
  }
  for (const dato of panel.querySelectorAll("[data-dato]")) {
    const nombre = dato.dataset.dato;
    const valor = numero.format(contexto[nombre]);
    dato.textContent = nombre === "porcentaje" ? `${valor} %` : valor;
  }
  for (const medidor of panel.querySelectorAll("progress")) {
    medidor.value = contexto.porcentaje;
    medidor.dataset.nivel = contexto.porcentaje >= contexto.umbralResumen ? "alto" : "normal";
  }
  panel.querySelector("[data-estado-contexto]").textContent = estadoDe(contexto);
  panel.hidden = false;
}

document.addEventListener("click", (evento) => {
  const panel = buscarPanel();
  if (panel && !panel.contains(evento.target)) {
    panel.open = false;
  }
});
document.addEventListener("keydown", (evento) => {
  const panel = buscarPanel();
  if (evento.key === "Escape" && panel?.open) {
    panel.open = false;
    panel.querySelector("summary").focus();
  }
});

const inicial = buscarPanel()?.dataset.inicial;
if (inicial) {
  mostrarContexto(JSON.parse(inicial));
}

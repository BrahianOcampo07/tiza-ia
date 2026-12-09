// Acciones de la pestaña «Suscripción» de la ventana de ajustes (solicitar o cancelar un plan). El contenido llega como
// fragmento del servidor; tras cada acción se pide a ajustes.js que lo recargue y muestre el resultado.
import { solicitar } from "./api.js";

function estadoDe(origen) {
  return origen.closest("#ajustes-suscripcion")?.querySelector("#estado-accion");
}

async function ejecutar(origen, operacion, exito) {
  const estado = estadoDe(origen);
  const anunciar = (texto, esError = false) => {
    if (!estado) return;
    estado.textContent = texto;
    estado.classList.toggle("text-error", esError);
  };
  anunciar("Procesando…");
  origen.disabled = true;
  try {
    await operacion();
    document.dispatchEvent(new CustomEvent("tiza:recargar-ajustes", { detail: { seccion: "suscripcion", aviso: exito } }));
  } catch (error) {
    anunciar(error.codigo === "SESION_CADUCADA"
      ? "Tu sesión caducó. Recarga la página para iniciar sesión de nuevo." : error.message, true);
    origen.disabled = false;
  }
}

document.addEventListener("click", (evento) => {
  const pedir = evento.target.closest("#ajustes-suscripcion [data-solicitar]");
  if (pedir) {
    ejecutar(pedir, () => solicitar("POST", "/api/suscripcion/solicitud", { planId: Number(pedir.dataset.id) }), "Solicitud enviada.");
    return;
  }
  const cancelar = evento.target.closest("#ajustes-suscripcion #cancelar-solicitud");
  if (cancelar) ejecutar(cancelar, () => solicitar("DELETE", "/api/suscripcion/solicitud"), "Solicitud cancelada.");
});

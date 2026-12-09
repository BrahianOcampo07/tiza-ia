// Aviso de resultado que sobrevive a una recarga: tras guardar un cambio la página se recarga para mostrar los datos
// nuevos y, sin esto, la persona no vería ninguna confirmación de lo que acaba de hacer (heurística 1 de Nielsen).
const CLAVE = "tiza:aviso-pendiente";

/** Guarda el mensaje para mostrarlo en la próxima carga. */
export function recordarAviso(texto) {
  try {
    sessionStorage.setItem(CLAVE, texto);
  } catch (e) {
    // sin almacenamiento: simplemente no habrá aviso tras la recarga
  }
}

/** Muestra (y consume) el aviso pendiente en la región de estado indicada. */
export function mostrarAvisoPendiente(region) {
  try {
    const texto = sessionStorage.getItem(CLAVE);
    if (texto && region) {
      sessionStorage.removeItem(CLAVE);
      region.textContent = texto;
    }
  } catch (e) {
    // nada que mostrar
  }
}

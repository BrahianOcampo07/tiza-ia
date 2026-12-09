// Ventana «Plan y ajustes»: suscripción, apariencia, preferencias y cuenta (perfil). La suscripción y la cuenta se cargan como
// fragmentos de servidor al abrir su pestaña; /app/perfil y /app/suscripcion redirigen a /app?ajustes=… y abren esta ventana.
import { ErrorApi } from "./api.js";
import "./perfil.js";
import "./suscripcion.js";
import { aplicarPreferencias, guardarPreferencias, leerPreferencias, POR_DEFECTO } from "./preferencias.js";

const dialogo = document.getElementById("dialogo-ajustes");
if (dialogo) {
  const pestanas = [...dialogo.querySelectorAll('[role="tab"]')];
  const paneles = pestanas.map((t) => document.getElementById(t.getAttribute("aria-controls")));
  let disparador = null;

  // --- Pestañas (patrón WAI-ARIA: flechas, Inicio y Fin) ---
  function seleccionar(nombre, enfocar = false, cargar = true) {
    pestanas.forEach((t, i) => {
      const activa = t.dataset.tabAjustes === nombre;
      t.setAttribute("aria-selected", String(activa));
      t.tabIndex = activa ? 0 : -1;
      paneles[i].hidden = !activa;
      if (activa && enfocar) t.focus();
    });
    if (cargar && CONTENIDOS[nombre]) cargarContenido(nombre);
  }

  dialogo.querySelector('[role="tablist"]').addEventListener("keydown", (evento) => {
    const actual = pestanas.findIndex((t) => t === document.activeElement);
    if (actual < 0) return;
    const sigue = ["ArrowDown", "ArrowRight"].includes(evento.key);
    const antes = ["ArrowUp", "ArrowLeft"].includes(evento.key);
    let destino = null;
    if (sigue) destino = (actual + 1) % pestanas.length;
    else if (antes) destino = (actual - 1 + pestanas.length) % pestanas.length;
    else if (evento.key === "Home") destino = 0;
    else if (evento.key === "End") destino = pestanas.length - 1;
    if (destino !== null) {
      evento.preventDefault();
      seleccionar(pestanas[destino].dataset.tabAjustes, true);
    }
  });
  pestanas.forEach((t) => t.addEventListener("click", () => seleccionar(t.dataset.tabAjustes)));

  // --- Abrir y cerrar ---
  function abrir(nombre, origen) {
    disparador = origen;
    if (!dialogo.open) dialogo.showModal();
    seleccionar(nombre);
  }
  document.addEventListener("click", (evento) => {
    const origen = evento.target.closest("[data-abrir-ajustes]");
    if (!origen) return;
    evento.preventDefault();
    abrir(origen.dataset.abrirAjustes || "suscripcion", origen);
  });
  document.getElementById("ajustes-cerrar").addEventListener("click", () => dialogo.close());
  dialogo.addEventListener("click", (evento) => {
    if (evento.target === dialogo) dialogo.close(); // clic sobre el fondo
  });
  dialogo.addEventListener("close", () => {
    // Si el origen era una opción del menú de cuenta (ya cerrado), el foco vuelve al botón de la cuenta.
    const destino = disparador?.isConnected && disparador.offsetParent !== null ? disparador : document.getElementById("boton-cuenta");
    destino?.focus();
  });

  // --- Cuenta y suscripción: fragmentos HTML del servidor (los mismos que antes eran páginas aparte) ---
  const CONTENIDOS = {
    suscripcion: { destino: document.getElementById("ajustes-suscripcion"), url: "/app/ajustes/suscripcion", texto: "Cargando tu plan…" },
    cuenta: { destino: document.getElementById("ajustes-cuenta"), url: "/app/ajustes/cuenta", texto: "Cargando tu perfil…" },
  };

  function mensaje(texto, esError = false) {
    const p = document.createElement("p");
    p.className = esError ? "text-sm text-error" : "text-sm text-ceniza";
    p.textContent = texto;
    return p;
  }

  /** Carga el fragmento (HTML generado por el servidor; los textos ya van escapados) y lo muestra en su panel. */
  async function cargarContenido(nombre, aviso) {
    const { destino, url, texto } = CONTENIDOS[nombre];
    destino.setAttribute("aria-busy", "true");
    if (destino.dataset.estado !== "listo") destino.replaceChildren(mensaje(texto));
    try {
      const respuesta = await fetch(url, { headers: { Accept: "text/html" }, credentials: "same-origin" });
      if (respuesta.redirected) throw new ErrorApi(401, "SESION_CADUCADA", "Tu sesión caducó."); // la respuesta sería la página de acceso
      if (!respuesta.ok) throw new Error(String(respuesta.status));
      const documento = new DOMParser().parseFromString(await respuesta.text(), "text/html");
      destino.replaceChildren(...documento.body.childNodes);
      destino.dataset.estado = "listo";
      if (aviso) {
        const estado = destino.querySelector("#estado-accion");
        if (estado) estado.textContent = aviso;
      }
    } catch (error) {
      destino.dataset.estado = "error";
      const reintentar = document.createElement("button");
      reintentar.type = "button";
      reintentar.className = "btn-fantasma mt-3";
      reintentar.textContent = "Reintentar";
      reintentar.addEventListener("click", () => cargarContenido(nombre));
      destino.replaceChildren(
        mensaje(error instanceof ErrorApi && error.codigo === "SESION_CADUCADA"
          ? "Tu sesión caducó. Recarga la página para iniciar sesión de nuevo." : "No pudimos cargar esta sección.", true),
        reintentar);
    } finally {
      destino.setAttribute("aria-busy", "false");
    }
  }

  // Otros módulos (suscripcion.js) piden recargar la pestaña tras una acción, con un aviso para mostrar.
  document.addEventListener("tiza:recargar-ajustes", (evento) => cargarContenido(evento.detail.seccion, evento.detail.aviso));

  // --- Apariencia y preferencias (se aplican y guardan al instante) ---
  const radios = [...dialogo.querySelectorAll('input[type="radio"]')];
  const interruptor = dialogo.querySelector('input[name="movimiento"]');
  const ayudaEnvio = document.getElementById("ayuda-envio-ajustes");

  function mostrar(p) {
    radios.forEach((r) => { r.checked = p[r.name] === r.value; });
    interruptor.checked = p.reducirMovimiento;
    ayudaEnvio.textContent = p.envio === "enter"
      ? "Enter envía; Mayús + Enter inserta un salto de línea."
      : "Ctrl + Enter envía; Enter inserta un salto de línea.";
  }

  dialogo.addEventListener("change", (evento) => {
    const campo = evento.target;
    if (!(campo instanceof HTMLInputElement) || !(campo.name in POR_DEFECTO || campo.name === "movimiento")) return;
    const p = leerPreferencias();
    if (campo.name === "movimiento") p.reducirMovimiento = campo.checked;
    else p[campo.name] = campo.value;
    guardarPreferencias(p);
    mostrar(p);
  });
  document.getElementById("ajustes-restablecer").addEventListener("click", () => {
    guardarPreferencias({ ...POR_DEFECTO });
    mostrar({ ...POR_DEFECTO });
  });

  const inicial = leerPreferencias();
  aplicarPreferencias(inicial);
  mostrar(inicial);
  seleccionar("suscripcion", false, false); // deja los paneles en un estado coherente (el primero visible al abrir)

  // Enlace directo (/app?ajustes=cuenta|suscripcion): abre la ventana y limpia la dirección.
  const pedida = new URLSearchParams(window.location.search).get("ajustes");
  if (pedida && CONTENIDOS[pedida]) {
    abrir(pedida, null);
    const url = new URL(window.location.href);
    url.searchParams.delete("ajustes");
    window.history.replaceState(null, "", url.pathname + url.search + url.hash);
  }
}

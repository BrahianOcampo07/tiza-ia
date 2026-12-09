// La salida de la IA se construye con nodos DOM y textContent (nunca innerHTML): no se interpreta como HTML.
import { enviarFlujo } from "./api.js";
import { mostrarContexto } from "./contexto.js";
import { renderizarMarkdown } from "./markdown.js";
import { actualizarConsumo } from "./consumo.js";
import { agregarConversacionAlHistorial } from "./historial.js";
import { leerPreferencias, movimientoReducido } from "./preferencias.js";

const formulario = document.getElementById("formulario-consulta");
const campo = document.getElementById("texto");
const botonEnviar = document.getElementById("boton-enviar");
const estado = document.getElementById("estado-envio");
const contador = document.getElementById("contador");
const principal = document.getElementById("contenido");
const formatoDiaMes = new Intl.DateTimeFormat("es-CO", { day: "numeric", month: "long" });
const limite = formulario ? Number(formulario.dataset.limite) : 0;

let zona = document.getElementById("zona-mensajes");
let lista = document.getElementById("lista-mensajes");
let botonFinal = document.getElementById("ir-al-final");

let idActual = formulario?.dataset.conversacion || null;
let generando = false;
let controlador = null;
let navegando = false;
let pegado = true;

const UMBRAL_PEGADO_PX = 80;
const ESPERA_LARGA_MS = 6000;
const GUARDA_DOBLE_CLIC_MS = 600;
let inicioGeneracion = 0;

const claveBorrador = () => `tiza:borrador:${window.location.pathname}`;

function guardarBorrador(texto) {
  try {
    if (texto) {
      sessionStorage.setItem(claveBorrador(), texto);
    } else {
      sessionStorage.removeItem(claveBorrador());
    }
  } catch (e) {
    // el almacenamiento puede no estar disponible (navegación privada)
  }
}

function leerBorrador() {
  try {
    return sessionStorage.getItem(claveBorrador()) ?? "";
  } catch (e) {
    return "";
  }
}

function recargarConservandoBorrador(texto) {
  guardarBorrador(texto);
  navegando = true;
  window.location.reload();
}

const formatoHora = new Intl.DateTimeFormat("es-CO", { hour: "numeric", minute: "2-digit" });

function ponerHora(elemento, iso) {
  const fecha = new Date(iso);
  if (Number.isNaN(fecha.getTime())) {
    return;
  }
  elemento.hidden = false;
  elemento.setAttribute("datetime", fecha.toISOString());
  elemento.textContent = formatoHora.format(fecha);
  elemento.title = fecha.toLocaleString("es-CO", { dateStyle: "long", timeStyle: "short" });
}

function esHoy(fecha) {
  return fecha.toDateString() === new Date().toDateString();
}

function ponerDivisor(elemento, iso) {
  const fecha = new Date(iso);
  if (Number.isNaN(fecha.getTime())) {
    return;
  }
  const dia = formatoDiaMes.format(fecha);
  elemento.textContent = esHoy(fecha) ? `Hoy · ${dia}` : dia;
}

function ponerInicio(elemento, iso) {
  const fecha = new Date(iso);
  if (Number.isNaN(fecha.getTime())) {
    return;
  }
  elemento.setAttribute("datetime", fecha.toISOString());
  elemento.textContent = `${esHoy(fecha) ? "hoy" : formatoDiaMes.format(fecha)}, ${formatoHora.format(fecha)}`;
}

function ponerSaludo() {
  const franjaEl = document.querySelector("#saludo [data-franja]");
  if (!franjaEl) {
    return;
  }
  const hora = new Date().getHours();
  franjaEl.textContent = hora < 12 ? "Buenos días" : hora < 19 ? "Buenas tardes" : "Buenas noches";
}

let temporizadorAnuncio;
function anunciar(mensaje, duracionMs = 4000) {
  if (!estado) {
    return;
  }
  estado.textContent = mensaje;
  clearTimeout(temporizadorAnuncio);
  if (duracionMs > 0) {
    temporizadorAnuncio = setTimeout(() => {
      if (estado.textContent === mensaje) {
        estado.textContent = "";
      }
    }, duracionMs);
  }
}

function distanciaAlFinal() {
  return zona.scrollHeight - zona.scrollTop - zona.clientHeight;
}

/** Mientras dura un desplazamiento suave hecho por el botón, los eventos de scroll no cuentan como «la persona subió». */
let ignorarScrollHasta = 0;

function irAlFinal(suave = false) {
  if (suave && !movimientoReducido()) {
    ignorarScrollHasta = performance.now() + 800;
  }
  zona.scrollTo({ top: zona.scrollHeight, behavior: suave && !movimientoReducido() ? "smooth" : "auto" });
}

function ocultarBotonFinal() {
  if (botonFinal) {
    botonFinal.hidden = true;
  }
}

function alCrecer() {
  if (pegado) {
    irAlFinal();
    ocultarBotonFinal();
  } else if (botonFinal && generando) {
    botonFinal.hidden = false;
    botonFinal.querySelector("[data-etiqueta]").textContent = "Nueva respuesta";
  }
}

function enlazarZona() {
  zona = document.getElementById("zona-mensajes");
  lista = document.getElementById("lista-mensajes");
  botonFinal = document.getElementById("ir-al-final");
  pegado = true;
  zona.addEventListener("scroll", () => {
    const alFinal = distanciaAlFinal() <= UMBRAL_PEGADO_PX;
    if (performance.now() < ignorarScrollHasta) {
      pegado = pegado || alFinal;
      if (pegado) {
        ocultarBotonFinal();
      }
      return;
    }
    pegado = alFinal;
    if (pegado) {
      ocultarBotonFinal();
    }
  }, { passive: true });
  botonFinal?.addEventListener("click", () => {
    pegado = true;
    irAlFinal(true);
    ocultarBotonFinal();
    campo?.focus();
  });
}

function clonar(idPlantilla) {
  return document.getElementById(idPlantilla).content.firstElementChild.cloneNode(true);
}

function convertirEnConversacion() {
  const nueva = document.getElementById("vista-nueva");
  if (!nueva) {
    return;
  }
  const vista = clonar("plantilla-vista-conversacion");
  vista.querySelector("[data-titulo-conversacion]").textContent = "Nueva consulta";
  principal.replaceChild(vista, nueva);
  const ranura = vista.querySelector("#ranura-compositor");
  ranura.classList.remove("hidden");
  ranura.append(formulario);
  formulario.querySelector(".compositor").dataset.forma = "compacto";
  campo.rows = 1;
  campo.placeholder = "Pregunta algo más sobre este caso…";
  enlazarZona();
  actualizarContador();
}

const ENTREGA = { enviando: "Enviando", enviado: "Enviado", visto: "Visto: Tiza.ia está respondiendo" };

/** Estado de entrega del mensaje de la persona: enviando → enviado (✓) → visto (✓✓). */
function marcarEntrega(burbuja, estadoEntrega) {
  const marca = burbuja?.querySelector("[data-entrega]");
  if (!marca) {
    return;
  }
  marca.dataset.estado = estadoEntrega;
  marca.title = ENTREGA[estadoEntrega];
  marca.querySelector("[data-entrega-texto]").textContent = ENTREGA[estadoEntrega];
}

/** Último mensaje de la persona en la conversación (al que responde la IA). */
function ultimaBurbuja() {
  return [...lista.querySelectorAll("[data-mensaje-usuario]")].at(-1) ?? null;
}

function agregarMensajeUsuario(texto) {
  const nodo = clonar("plantilla-usuario");
  nodo.classList.add("aparece");
  nodo.querySelector("[data-texto]").textContent = texto;
  ponerHora(nodo.querySelector("[data-hora]"), new Date().toISOString());
  marcarEntrega(nodo, "enviando");
  lista.append(nodo);
  return nodo;
}

let indicador = null;
let temporizadorEspera = null;
function mostrarEscribiendo() {
  quitarEscribiendo();
  indicador = clonar("plantilla-escribiendo");
  lista.append(indicador);
  temporizadorEspera = setTimeout(() => {
    const espera = indicador?.querySelector("[data-mensaje-espera]");
    if (espera) {
      espera.textContent = "Sigue trabajando en tu respuesta…";
    }
  }, ESPERA_LARGA_MS);
}

function quitarEscribiendo() {
  clearTimeout(temporizadorEspera);
  indicador?.remove();
  indicador = null;
}

let respuesta = null;

function crearRespuesta() {
  marcarEntrega(ultimaBurbuja(), "visto");
  const nodo = clonar("plantilla-asistente");
  nodo.classList.add("generando", "aparece");
  nodo.querySelector("[data-hora]").hidden = true;
  nodo.querySelector("[data-texto]").textContent = "";
  lista.append(nodo);
  return { nodo, contenido: nodo.querySelector("[data-markdown]"), texto: "", cuadro: 0 };
}

function pintar(r) {
  r.cuadro = 0;
  r.contenido.classList.remove("whitespace-pre-wrap");
  renderizarMarkdown(r.texto, r.contenido);
  alCrecer();
}

function alFragmento(texto) {
  if (!respuesta) {
    quitarEscribiendo();
    respuesta = crearRespuesta();
  }
  respuesta.texto += texto;
  if (!respuesta.cuadro) {
    respuesta.cuadro = requestAnimationFrame(() => pintar(respuesta));
  }
}

function finalizarRespuesta(textoFinal, creado, interrumpida, documento) {
  if (!respuesta) {
    quitarEscribiendo();
    respuesta = crearRespuesta();
  }
  cancelAnimationFrame(respuesta.cuadro);
  respuesta.texto = textoFinal ?? respuesta.texto;
  const { nodo, contenido } = respuesta;
  contenido.dataset.crudo = respuesta.texto;
  contenido.classList.remove("whitespace-pre-wrap");
  const referencias = renderizarMarkdown(respuesta.texto, contenido);
  nodo.classList.remove("generando");
  ponerHora(nodo.querySelector("[data-hora]"), creado ?? new Date().toISOString());
  nodo.querySelector("[data-leyenda-referencias]").hidden = referencias === 0;
  nodo.querySelector("[data-acciones]").hidden = false;
  const tipo = documento ?? consultaActual?.documento;
  if (tipo) {
    nodo.dataset.documento = tipo;
    nodo.querySelector("[data-descargar]").hidden = false;
  }
  if (interrumpida) {
    nodo.dataset.interrumpida = "true";
    nodo.querySelector("[data-estado]").hidden = false;
    nodo.querySelector("[data-nota-interrumpida]").hidden = false;
  }
  respuesta = null;
  alCrecer();
}

function descartarRespuesta() {
  quitarEscribiendo();
  if (respuesta) {
    cancelAnimationFrame(respuesta.cuadro);
    respuesta.nodo.remove();
    respuesta = null;
  }
}

function mostrarError(error, alReintentar, alEditar) {
  lista.querySelectorAll('[role="alert"]').forEach((nodo) => nodo.remove());
  const nodo = clonar("plantilla-error");
  const sinConexion = error.codigo === "SIN_CONEXION";
  nodo.querySelector("[data-titulo-error]").textContent = sinConexion ? "Sin conexión" : "No pudimos obtener la respuesta";
  nodo.querySelector("[data-texto]").textContent = error.message;
  if (!idActual) {
    nodo.querySelector("[data-nota-conservada]").hidden = true;
  }
  nodo.querySelector("[data-reintentar]").addEventListener("click", () => {
    nodo.remove();
    alReintentar();
  });
  nodo.querySelector("[data-editar]").addEventListener("click", () => {
    nodo.remove();
    alEditar();
    campo.focus();
  });
  lista.append(nodo);
  pegado = true;
  alCrecer();
  nodo.querySelector("[data-reintentar]").focus();
}

function ajustarCampo() {
  campo.style.height = "auto";
  campo.style.height = `${campo.scrollHeight}px`;
}

function actualizarContador() {
  contador.textContent = `${campo.value.length} / ${limite}`;
  contador.classList.toggle("text-error", campo.value.length > limite * 0.9);
  if (!generando) {
    botonEnviar.dataset.vacio = String(campo.value.trim() === "");
  }
  ajustarCampo();
}

function fijarGenerando(activo) {
  generando = activo;
  botonEnviar.querySelector(".icono-enviar").classList.toggle("hidden", activo);
  botonEnviar.querySelector(".icono-detener").classList.toggle("hidden", !activo);
  const etiqueta = activo ? "Detener generación" : "Enviar consulta";
  botonEnviar.setAttribute("aria-label", etiqueta);
  botonEnviar.title = etiqueta;
  botonEnviar.dataset.vacio = String(!activo && campo.value.trim() === "");
  botonEnviar.dataset.generando = String(activo);
  lista?.setAttribute("aria-busy", String(activo));
}

let consultaActual = null;

async function transmitir(url, cuerpo, texto) {
  controlador = new AbortController();
  consultaActual = { texto, detenida: false, documento: cuerpo?.tipo ?? (cuerpo ? null : consultaActual?.documento) };
  inicioGeneracion = Date.now();
  fijarGenerando(true);
  anunciar("Generando respuesta…", 0);
  mostrarEscribiendo();
  pegado = true;
  alCrecer();
  let terminado = false;
  try {
    await enviarFlujo(url, cuerpo, (nombre, datos) => {
      if (nombre === "inicio") {
        alInicio(datos);
      } else if (nombre === "fragmento") {
        alFragmento(datos.t);
      } else if (nombre === "fin") {
        terminado = true;
        finalizarRespuesta(datos.mensaje.contenido, datos.mensaje.creado, datos.interrumpida, datos.mensaje.documento);
        anunciar(datos.interrumpida ? "La respuesta se interrumpió." : "Respuesta lista.");
        actualizarConsumo();
        mostrarContexto(datos.contexto);
      } else if (nombre === "error") {
        terminado = true;
        alErrorDelServidor(datos, texto);
      }
    }, controlador.signal);
    if (!terminado) {
      throw Object.assign(new Error("flujo incompleto"), { codigo: "SIN_CONEXION" });
    }
  } catch (error) {
    alTerminarConFallo(error, texto);
  } finally {
    controlador = null;
    if (!navegando) {
      fijarGenerando(false);
      // Solo se devuelve el foco al campo si la persona no lo movió a otra parte (p. ej., al menú del historial).
      const activo = document.activeElement;
      if (!activo || activo === document.body || activo === botonEnviar) {
        campo.focus();
      }
    }
  }
}

function alInicio({ idConversacion, titulo }) {
  const burbuja = ultimaBurbuja();
  if (burbuja?.querySelector("[data-entrega]")?.dataset.estado === "enviando") {
    marcarEntrega(burbuja, "enviado");
  }
  const eraNueva = !idActual;
  idActual = idConversacion;
  const barra = document.getElementById("barra-lateral");
  if (barra) {
    barra.dataset.activa = idConversacion;
  }
  if (eraNueva) {
    window.history.replaceState(null, "", `/app/c/${idConversacion}`);
    document.title = `${titulo} · Tiza IA`;
    const encabezado = document.querySelector("[data-titulo-conversacion]");
    if (encabezado) {
      encabezado.textContent = titulo;
    }
    agregarConversacionAlHistorial(idConversacion, titulo);
  }
}

function alErrorDelServidor(datos, texto) {
  descartarRespuesta();
  if (datos.idConversacion && !idActual) {
    idActual = datos.idConversacion;
  }
  anunciar("No se pudo obtener la respuesta.");
  mostrarError({ codigo: datos.codigo, message: datos.mensaje }, reintentarRespuesta, () => editarConsulta(texto));
}

function alTerminarConFallo(error, texto) {
  if (error.name === "AbortError") {
    alDetenerPorLaPersona(texto);
    return;
  }
  if (error.codigo === "SESION_CADUCADA") {
    descartarRespuesta();
    recargarConservandoBorrador(texto);
    return;
  }
  if (error.idConversacion && !idActual) {
    idActual = error.idConversacion;
  }
  if (respuesta && respuesta.texto.trim()) {
    finalizarRespuesta(respuesta.texto, null, true);
    anunciar("Se perdió la conexión: la respuesta quedó incompleta.");
    return;
  }
  descartarRespuesta();
  if (!idActual) {
    quitarBurbujaDeUsuario();
  }
  anunciar("No se pudo obtener la respuesta.");
  mostrarError(error, () => (idActual ? reintentarRespuesta() : enviar(texto)), () => editarConsulta(texto));
}

function alDetenerPorLaPersona(texto) {
  if (respuesta && respuesta.texto.trim()) {
    finalizarRespuesta(respuesta.texto, null, true);
    anunciar("Generación detenida. La respuesta parcial quedó guardada.");
    return;
  }
  descartarRespuesta();
  anunciar("Generación detenida.");
  if (idActual) {
    mostrarError({ codigo: "DETENIDA", message: "Detuviste la generación antes de recibir texto." }, reintentarRespuesta, () => editarConsulta(texto));
  } else {
    quitarBurbujaDeUsuario();
    campo.value = texto;
    actualizarContador();
  }
}

function quitarBurbujaDeUsuario() {
  [...lista.querySelectorAll("[data-mensaje-usuario]")].at(-1)?.remove();
}

function detener() {
  if (Date.now() - inicioGeneracion < GUARDA_DOBLE_CLIC_MS) {
    return;
  }
  controlador?.abort();
}

function reintentarRespuesta() {
  if (generando || !idActual) {
    return;
  }
  transmitir(`/api/conversaciones/${encodeURIComponent(idActual)}/responder/flujo`, undefined, consultaActual?.texto ?? "");
}

function editarConsulta(texto) {
  campo.value = texto;
  actualizarContador();
}

function enviar(texto) {
  if (!lista) {
    convertirEnConversacion();
  }
  document.getElementById("estado-vacio")?.remove();
  agregarMensajeUsuario(texto);
  campo.value = "";
  guardarBorrador("");
  actualizarContador();
  const url = idActual ? `/api/conversaciones/${encodeURIComponent(idActual)}/mensajes/flujo` : "/api/conversaciones/flujo";
  return transmitir(url, { texto }, texto);
}

const dialogoDocumento = document.getElementById("dialogo-documento");
const formularioDocumento = document.getElementById("formulario-documento");

function pedirDocumento(evento) {
  evento.preventDefault();
  dialogoDocumento.close();
  if (generando || !idActual) {
    return;
  }
  const { tipo, indicaciones } = formularioDocumento.elements;
  const extra = indicaciones.value.trim();
  // Mismo texto que guarda el servidor.
  const peticion = `Genera un borrador de «${tipo.selectedOptions[0].textContent}» a partir de este caso.`
    + (extra ? `\n\nIndicaciones: ${extra}` : "");
  agregarMensajeUsuario(peticion);
  transmitir(`/api/conversaciones/${encodeURIComponent(idActual)}/documentos/flujo`, { tipo: tipo.value, indicaciones: extra }, peticion);
  formularioDocumento.reset();
}

/** Descarga el borrador como un archivo que Word abre, a partir del contenido ya renderizado. */
function descargarBorrador(articulo) {
  const serializador = new XMLSerializer();
  const cuerpo = [...articulo.querySelector("[data-markdown]").childNodes].map((n) => serializador.serializeToString(n)).join("");
  const archivo = new Blob([`<html><head><meta charset="utf-8"></head><body>${cuerpo}</body></html>`], { type: "application/msword" });
  const enlace = document.createElement("a");
  enlace.href = URL.createObjectURL(archivo);
  enlace.download = `borrador-${articulo.dataset.documento.toLowerCase()}.doc`;
  enlace.click();
  URL.revokeObjectURL(enlace.href);
  anunciar("Borrador descargado.");
}

formularioDocumento?.addEventListener("submit", pedirDocumento);
document.getElementById("cancelar-documento")?.addEventListener("click", () => dialogoDocumento.close());

function alEnviar(evento) {
  evento.preventDefault();
  if (generando) {
    detener();
    return;
  }
  const texto = campo.value.trim();
  if (!texto) {
    anunciar("Escribe una consulta antes de enviar.");
    campo.focus();
    return;
  }
  if (texto.length > limite) {
    anunciar(`La consulta supera los ${limite} caracteres permitidos.`);
    return;
  }
  enviar(texto);
}

function ponerAyudaDeEnvio() {
  const ayuda = document.getElementById("ayuda-envio");
  if (ayuda) {
    ayuda.textContent = leerPreferencias().envio === "ctrl"
      ? "Ctrl más Enter envía; Enter inserta un salto de línea."
      : "Enter envía; Mayús más Enter inserta un salto de línea.";
  }
}

if (formulario) {
  ponerAyudaDeEnvio();
  document.getElementById("dialogo-ajustes")?.addEventListener("change", ponerAyudaDeEnvio);
  formulario.addEventListener("submit", alEnviar);
  campo.addEventListener("input", () => {
    actualizarContador();
    guardarBorrador(campo.value);
  });
  formulario.addEventListener("click", (evento) => {
    if (evento.target === formulario || evento.target.closest(".compositor") === evento.target) {
      campo.focus();
    }
  });
  campo.addEventListener("keydown", (evento) => {
    // Con la preferencia «Ctrl + Enter», Enter inserta un salto de línea y Ctrl/Cmd + Enter envía.
    const conCtrl = leerPreferencias().envio === "ctrl";
    const pideEnviar = conCtrl ? (evento.ctrlKey || evento.metaKey) : !evento.shiftKey;
    if (evento.key === "Enter" && pideEnviar && !evento.isComposing) {
      evento.preventDefault();
      if (!generando) {
        formulario.requestSubmit();
      }
    } else if (evento.key === "Escape" && generando) {
      detener();
    }
  });
}

document.addEventListener("click", async (evento) => {
  const ejemplo = campo && evento.target.closest("[data-ejemplo]");
  if (ejemplo) {
    campo.value = ejemplo.dataset.textoEjemplo ?? ejemplo.textContent.trim();
    actualizarContador();
    guardarBorrador(campo.value);
    campo.focus();
    return;
  }
  if (evento.target.closest("[data-abrir-documento]")) {
    if (idActual && !generando) {
      dialogoDocumento.showModal();
    } else {
      anunciar(generando ? "Espera a que termine la respuesta." : "Primero describe el caso en una consulta.");
    }
    return;
  }
  const descargar = evento.target.closest("[data-descargar]");
  if (descargar) {
    descargarBorrador(descargar.closest("article"));
    return;
  }
  const copiar = evento.target.closest("[data-copiar]");
  if (copiar) {
    const contenido = copiar.closest("article").querySelector("[data-texto]");
    const texto = contenido.dataset.crudo ?? contenido.textContent;
    try {
      await navigator.clipboard.writeText(texto);
      const etiqueta = copiar.querySelector("[data-copiar-texto]") ?? copiar;
      etiqueta.textContent = "Copiado";
      anunciar("Respuesta copiada al portapapeles.");
      setTimeout(() => { etiqueta.textContent = "Copiar"; }, 2000);
    } catch (e) {
      anunciar("No se pudo copiar. Selecciona el texto y cópialo manualmente.");
    }
  }
});

document.querySelectorAll("time[data-hora][datetime]").forEach((hora) => ponerHora(hora, hora.getAttribute("datetime")));
document.querySelectorAll("time[data-divisor-fecha][datetime]").forEach((e) => ponerDivisor(e, e.getAttribute("datetime")));
document.querySelectorAll("time[data-iniciada][datetime]").forEach((e) => ponerInicio(e, e.getAttribute("datetime")));
ponerSaludo();
document.querySelectorAll("#lista-mensajes [data-mensaje-ia] [data-markdown]").forEach((contenido) => {
  const crudo = contenido.textContent;
  contenido.dataset.crudo = crudo;
  contenido.classList.remove("whitespace-pre-wrap");
  const referencias = renderizarMarkdown(crudo, contenido);
  contenido.closest("article").querySelector("[data-leyenda-referencias]").hidden = referencias === 0;
});
// Mensajes guardados: «visto» si ya tienen respuesta; si no, «enviado».
document.querySelectorAll("[data-mensaje-usuario]").forEach((burbuja) => {
  marcarEntrega(burbuja, burbuja.nextElementSibling?.matches("[data-mensaje-ia]") ? "visto" : "enviado");
});
if (zona) {
  enlazarZona();
}
if (campo) {
  const borrador = leerBorrador();
  if (borrador && !campo.value) {
    campo.value = borrador;
  }
  actualizarContador();
}
if (idActual && lista) {
  irAlFinal();
}

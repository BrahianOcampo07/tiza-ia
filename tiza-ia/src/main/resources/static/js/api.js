// Único lugar que llama a fetch: añade la cabecera CSRF y unifica los errores de la API.

export class ErrorApi extends Error {
  constructor(estado, codigo, mensaje, idConversacion = null) {
    super(mensaje);
    this.estado = estado;
    this.codigo = codigo;
    this.idConversacion = idConversacion;
  }
}

function cabeceras() {
  const cabeceras = { "Content-Type": "application/json", Accept: "application/json" };
  const token = document.querySelector('meta[name="csrf-token"]')?.content;
  const nombre = document.querySelector('meta[name="csrf-header"]')?.content;
  if (token && nombre) {
    cabeceras[nombre] = token;
  }
  return cabeceras;
}

async function enviarJson(metodo, url, cuerpo) {
  let respuesta;
  try {
    respuesta = await fetch(url, { method: metodo, headers: cabeceras(), body: JSON.stringify(cuerpo) });
  } catch (e) {
    throw new ErrorApi(0, "SIN_CONEXION", "No hay conexión con el servidor. Revisa tu red e intenta de nuevo.");
  }
  const datos = await respuesta.json().catch(() => null);
  const detalle = datos?.error;
  if (respuesta.status === 401 || (respuesta.status === 403 && detalle?.codigo === "CSRF_INVALIDO")) {
    throw new ErrorApi(respuesta.status, "SESION_CADUCADA", "Tu sesión caducó. Inicia sesión de nuevo para continuar.");
  }
  if (!respuesta.ok) {
    throw new ErrorApi(
      respuesta.status,
      detalle?.codigo ?? "ERROR_DESCONOCIDO",
      detalle?.mensaje ?? "No pudimos completar la solicitud. Intenta de nuevo.",
      detalle?.idConversacion ?? null,
    );
  }
  return datos;
}

export async function enviarFlujo(url, cuerpo, alEvento, senal) {
  const encabezados = { ...cabeceras(), Accept: "text/event-stream, application/json" };
  let respuesta;
  try {
    respuesta = await fetch(url, { method: "POST", headers: encabezados, body: cuerpo === undefined ? undefined : JSON.stringify(cuerpo), signal: senal });
  } catch (e) {
    if (e.name === "AbortError") throw e;
    throw new ErrorApi(0, "SIN_CONEXION", "No hay conexión con el servidor. Revisa tu red e intenta de nuevo.");
  }
  if (!respuesta.ok) {
    const datos = await respuesta.json().catch(() => null);
    const detalle = datos?.error;
    if (respuesta.status === 401 || (respuesta.status === 403 && detalle?.codigo === "CSRF_INVALIDO")) {
      throw new ErrorApi(respuesta.status, "SESION_CADUCADA", "Tu sesión caducó. Inicia sesión de nuevo para continuar.");
    }
    throw new ErrorApi(respuesta.status, detalle?.codigo ?? "ERROR_DESCONOCIDO",
      detalle?.mensaje ?? "No pudimos completar la solicitud. Intenta de nuevo.", detalle?.idConversacion ?? null);
  }
  const lector = respuesta.body.getReader();
  const decodificador = new TextDecoder();
  let pendiente = "";
  try {
    for (;;) {
      const { value, done } = await lector.read();
      if (done) break;
      pendiente += decodificador.decode(value, { stream: true });
      let corte;
      while ((corte = pendiente.indexOf("\n\n")) >= 0) {
        const bloque = pendiente.slice(0, corte);
        pendiente = pendiente.slice(corte + 2);
        let nombre = "message";
        let datos = "";
        for (const linea of bloque.split("\n")) {
          if (linea.startsWith("event:")) nombre = linea.slice(6).trim();
          else if (linea.startsWith("data:")) datos += linea.slice(5).trim();
        }
        if (datos) alEvento(nombre, JSON.parse(datos));
      }
    }
  } catch (e) {
    if (e.name === "AbortError") throw e;
    throw new ErrorApi(0, "SIN_CONEXION", "Se perdió la conexión mientras se generaba la respuesta.");
  }
}

export function solicitar(metodo, url, cuerpo) {
  return enviarJson(metodo, url, cuerpo);
}

export function crearConversacion(texto) {
  return enviarJson("POST", "/api/conversaciones", { texto });
}

export function enviarMensaje(idConversacion, texto) {
  return enviarJson("POST", `/api/conversaciones/${encodeURIComponent(idConversacion)}/mensajes`, { texto });
}

export function guardarPerfil(nombre, institucion) {
  return enviarJson("PUT", "/api/yo", { nombre, institucion });
}

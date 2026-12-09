import { solicitar } from "./api.js";
import { recordarAviso, mostrarAvisoPendiente } from "./avisos.js";
import { confirmar } from "./dialogos.js";
import { errorDeInstitucion, errorDeNombre, limpiar } from "./validaciones.js";

const estado = document.getElementById("estado-accion");

function anunciar(texto, esError = false) {
  if (!estado) return;
  estado.textContent = texto;
  estado.classList.toggle("text-error", esError);
}

mostrarAvisoPendiente(estado);

function mensajeDe(error) {
  return error.codigo === "SESION_CADUCADA" ? "Tu sesión caducó. Recarga la página para iniciar sesión de nuevo." : error.message;
}

async function ejecutar(operacion, mensajeExito, destino = null) {
  anunciar("Procesando…");
  try {
    await operacion();
    anunciar(mensajeExito);
    recordarAviso(mensajeExito); // la página se recarga: el aviso se muestra al volver a cargarla
    if (destino) {
      window.location.assign(destino);
    } else {
      window.location.reload();
    }
  } catch (error) {
    anunciar(mensajeDe(error), true);
  }
}

const acciones = {
  suspender: {
    confirmar: (d) => [`¿Suspender la cuenta de ${d.nombre}?`, "Perderá el acceso al servicio de inmediato. Podrás reactivarla cuando quieras.", "Suspender", true],
    ejecutar: (d) => ejecutar(() => solicitar("POST", `/api/admin/usuarios/${d.id}/suspender`), "Cuenta suspendida."),
  },
  reactivar: {
    confirmar: (d) => [`¿Reactivar la cuenta de ${d.nombre}?`, "Recuperará el acceso al servicio.", "Reactivar"],
    ejecutar: (d) => ejecutar(() => solicitar("POST", `/api/admin/usuarios/${d.id}/reactivar`), "Cuenta reactivada."),
  },
  eliminar: {
    confirmar: (d) => [`¿Eliminar la cuenta de ${d.nombre}?`,
      "Se borrarán la cuenta, sus conversaciones y su historial de suscripciones. Esta acción no se puede deshacer.", "Eliminar definitivamente", true],
    ejecutar: (d) => ejecutar(() => solicitar("DELETE", `/api/admin/usuarios/${d.id}`), "Cuenta eliminada.", "/admin/usuarios"),
  },
  "activar-suscripcion": {
    confirmar: (d) => [`¿Activar el plan ${d.plan} para ${d.nombre}?`, "Reemplaza su suscripción actual y empieza de inmediato.", "Activar"],
    ejecutar: (d) => ejecutar(() => solicitar("POST", `/api/admin/suscripciones/${d.id}/activar`), "Suscripción activada."),
  },
  "renovar-suscripcion": {
    confirmar: (d) => [`¿Renovar el plan ${d.plan} de ${d.nombre}?`, "Se suma un periodo a la suscripción.", "Renovar"],
    ejecutar: (d) => ejecutar(() => solicitar("POST", `/api/admin/suscripciones/${d.id}/renovar`), "Suscripción renovada."),
  },
  "cancelar-suscripcion": {
    confirmar: (d) => d.pendiente === "true"
      ? [`¿Rechazar la solicitud de ${d.nombre}?`, `Se descarta la solicitud del plan ${d.plan}.`, "Rechazar", true]
      : [`¿Cancelar el plan ${d.plan} de ${d.nombre}?`, "El usuario no podrá hacer consultas hasta que se le asigne otro plan.", "Cancelar suscripción", true],
    ejecutar: (d) => ejecutar(() => solicitar("POST", `/api/admin/suscripciones/${d.id}/cancelar`), "Suscripción actualizada."),
  },
  "activo-plan": {
    confirmar: (d) => d.activo === "true"
      ? [`¿Activar el plan ${d.nombre}?`, "Volverá a poder contratarse.", "Activar"]
      : [`¿Desactivar el plan ${d.nombre}?`, "No se podrá contratar de nuevo; las suscripciones existentes no cambian.", "Desactivar", true],
    ejecutar: (d) => ejecutar(() => solicitar("PUT", `/api/admin/planes/${d.id}/activo`, { activo: d.activo === "true" }), "Plan actualizado."),
  },
};

document.addEventListener("click", async (evento) => {
  const boton = evento.target.closest("[data-accion]");
  if (!boton) return;
  const accion = acciones[boton.dataset.accion];
  if (!accion) return;
  const [titulo, texto, etiqueta, destructivo = false] = accion.confirmar(boton.dataset);
  boton.disabled = true;
  try {
    if (await confirmar(titulo, texto, etiqueta, destructivo)) {
      await accion.ejecutar(boton.dataset);
    }
  } finally {
    boton.disabled = false;
  }
});

const formularioEdicion = document.getElementById("formulario-edicion");
if (formularioEdicion) {
  const campos = [
    { campo: formularioEdicion.elements.nombre, mensaje: document.getElementById("error-nombre"), validar: errorDeNombre },
    { campo: formularioEdicion.elements.institucion, mensaje: document.getElementById("error-institucion"), validar: errorDeInstitucion },
  ];
  formularioEdicion.addEventListener("submit", async (evento) => {
    evento.preventDefault();
    let primero = null;
    for (const c of campos) {
      const texto = c.validar(c.campo.value);
      c.mensaje.textContent = texto;
      if (texto) {
        c.campo.setAttribute("aria-invalid", "true");
        primero ??= c.campo;
      } else {
        c.campo.removeAttribute("aria-invalid");
      }
    }
    if (primero) {
      primero.focus();
      return;
    }
    await ejecutar(() => solicitar("PUT", `/api/admin/usuarios/${formularioEdicion.dataset.id}`, {
      nombre: limpiar(formularioEdicion.elements.nombre.value),
      institucion: limpiar(formularioEdicion.elements.institucion.value),
    }), "Cambios guardados.");
  });
}

const formularioAsignar = document.getElementById("formulario-asignar");
formularioAsignar?.addEventListener("submit", async (evento) => {
  evento.preventDefault();
  await ejecutar(() => solicitar("POST", "/api/admin/suscripciones", {
    usuarioId: formularioAsignar.dataset.usuario,
    planId: Number(formularioAsignar.elements.planId.value),
  }), "Plan asignado.");
});

const formularioAsignarGlobal = document.getElementById("formulario-asignar-global");
formularioAsignarGlobal?.addEventListener("submit", async (evento) => {
  evento.preventDefault();
  if (!formularioAsignarGlobal.elements.usuarioId.value) {
    anunciar("Elige un usuario.", true);
    formularioAsignarGlobal.elements.usuarioId.focus();
    return;
  }
  await ejecutar(() => solicitar("POST", "/api/admin/suscripciones", {
    usuarioId: formularioAsignarGlobal.elements.usuarioId.value,
    planId: Number(formularioAsignarGlobal.elements.planId.value),
  }), "Suscripción asignada.");
});

const dialogoPlan = document.getElementById("dialogo-plan");
const formularioPlan = document.getElementById("formulario-plan");
let planEnEdicion = null;

function abrirPlan(tarjeta) {
  planEnEdicion = tarjeta?.dataset.planId ?? null;
  document.getElementById("titulo-dialogo-plan").textContent = tarjeta ? "Editar plan" : "Nuevo plan";
  document.getElementById("error-plan").textContent = "";
  const valor = (campo) => tarjeta?.querySelector(`[data-campo="${campo}"]`)?.textContent.trim() ?? "";
  const f = formularioPlan.elements;
  f.nombre.value = valor("nombre");
  f.descripcion.value = valor("descripcion");
  f.precio.value = tarjeta ? String(Number(valor("precio"))) : "";
  f.moneda.value = tarjeta ? valor("moneda") : "COP";
  f.periodicidad.value = tarjeta ? valor("periodicidad") : "MENSUAL";
  f.limiteConsultas.value = valor("limite");
  f.limiteTokens.value = tarjeta ? valor("tokens") : "";
  f.beneficios.value = tarjeta ? [...tarjeta.querySelectorAll('[data-campo="beneficios"] li')].map((li) => li.textContent.trim()).join("\n") : "";
  f.generaDocumentos.checked = valor("documentos") === "Sí";
  dialogoPlan.showModal();
  f.nombre.focus();
}

if (dialogoPlan && formularioPlan) {
  document.getElementById("boton-nuevo-plan").addEventListener("click", () => abrirPlan(null));
  document.getElementById("cancelar-plan").addEventListener("click", () => dialogoPlan.close());
  document.addEventListener("click", (evento) => {
    const editar = evento.target.closest('[data-accion="editar-plan"]');
    if (editar) abrirPlan(editar.closest("[data-plan-id]"));
  });
  formularioPlan.addEventListener("submit", async (evento) => {
    evento.preventDefault();
    const enviar = formularioPlan.querySelector('button[type="submit"]');
    if (enviar.disabled) return; // evita el doble envío
    const f = formularioPlan.elements;
    const cuerpo = {
      nombre: limpiar(f.nombre.value),
      descripcion: limpiar(f.descripcion.value),
      precio: f.precio.value === "" ? null : Number(f.precio.value),
      moneda: f.moneda.value,
      periodicidad: f.periodicidad.value,
      limiteConsultas: f.limiteConsultas.value === "" ? null : Number(f.limiteConsultas.value),
      limiteTokens: f.limiteTokens.value === "" ? null : Number(f.limiteTokens.value),
      generaDocumentos: f.generaDocumentos.checked,
      beneficios: f.beneficios.value.split("\n").map(limpiar).filter(Boolean),
    };
    enviar.disabled = true;
    try {
      await solicitar(planEnEdicion ? "PUT" : "POST", planEnEdicion ? `/api/admin/planes/${planEnEdicion}` : "/api/admin/planes", cuerpo);
      recordarAviso(planEnEdicion ? "Plan actualizado." : "Plan creado.");
      window.location.reload();
    } catch (error) {
      document.getElementById("error-plan").textContent = mensajeDe(error);
      enviar.disabled = false;
    }
  });
}

import { solicitar } from "./api.js";
import { confirmar, pedirNombre } from "./dialogos.js";

const barra = document.getElementById("barra-lateral");
const menu = document.getElementById("menu-conversacion");
const aviso = document.getElementById("aviso-historial");
const CLAVE_AVISO = "tiza:aviso-historial";
const idActiva = () => barra?.dataset.activa || null;

let botonAbierto = null;
let temporizadorAviso;

function mostrarAviso(texto) {
  aviso.textContent = texto;
  clearTimeout(temporizadorAviso);
  temporizadorAviso = setTimeout(() => { aviso.textContent = ""; }, 5000);
}

try {
  const pendiente = sessionStorage.getItem(CLAVE_AVISO);
  if (pendiente) {
    sessionStorage.removeItem(CLAVE_AVISO);
    mostrarAviso(pendiente);
  }
} catch (e) {
  // el almacenamiento puede no estar disponible: se ignora
}

const ACCIONES = {
  archivar: {
    url: (id) => `/api/conversaciones/${encodeURIComponent(id)}/archivar`,
    metodo: "POST",
    exito: "Conversación archivada.",
  },
  restaurar: {
    url: (id) => `/api/conversaciones/${encodeURIComponent(id)}/restaurar`,
    metodo: "POST",
    exito: "Conversación restaurada.",
  },
  eliminar: {
    url: (id) => `/api/conversaciones/${encodeURIComponent(id)}`,
    metodo: "DELETE",
    exito: "Conversación eliminada.",
    confirmacion: (titulo) => [
      `¿Eliminar «${titulo}»?`,
      "Se borrarán la conversación y todos sus mensajes de forma permanente. Esta acción no se puede deshacer.",
      "Eliminar definitivamente",
      true,
    ],
  },
};

const MAXIMO_TITULO = 80;

function validarNombre(texto) {
  if (!texto) return "Escribe un nombre para la conversación.";
  if (texto.length > MAXIMO_TITULO) return `El nombre admite hasta ${MAXIMO_TITULO} caracteres.`;
  return "";
}

async function renombrar(id, titulo) {
  const nuevo = await pedirNombre(titulo, validarNombre);
  if (nuevo === null || nuevo === titulo) return;
  try {
    await solicitar("PATCH", `/api/conversaciones/${encodeURIComponent(id)}`, { titulo: nuevo });
  } catch (error) {
    if (error.codigo === "SESION_CADUCADA") {
      window.location.reload();
      return;
    }
    mostrarAviso(error.message);
    return;
  }
  try {
    sessionStorage.setItem(CLAVE_AVISO, "Conversación renombrada.");
  } catch (e) {
    // el almacenamiento puede no estar disponible: se ignora
  }
  window.location.reload();
}

async function ejecutar(nombre, id, titulo) {
  if (nombre === "renombrar") {
    await renombrar(id, titulo);
    return;
  }
  const accion = ACCIONES[nombre];
  if (accion.confirmacion && !(await confirmar(...accion.confirmacion(titulo)))) {
    return;
  }
  try {
    await solicitar(accion.metodo, accion.url(id));
  } catch (error) {
    if (error.codigo === "SESION_CADUCADA") {
      window.location.reload();
      return;
    }
    if (error.estado !== 404) {
      mostrarAviso(error.message);
      return;
    }
  }
  try {
    sessionStorage.setItem(CLAVE_AVISO, accion.exito);
  } catch (e) {
    // el almacenamiento puede no estar disponible: se ignora
  }
  if (nombre !== "restaurar" && id === idActiva()) {
    window.location.assign("/app");
  } else {
    window.location.reload();
  }
}

function elementosVisibles() {
  return [...menu.querySelectorAll('[role="menuitem"]')].filter((e) => !e.hidden);
}

function cerrarMenu(devolverFoco = false) {
  if (!botonAbierto) return;
  const boton = botonAbierto;
  botonAbierto = null;
  menu.hidden = true;
  boton.setAttribute("aria-expanded", "false");
  if (devolverFoco) boton.focus();
}

function abrirMenu(boton) {
  cerrarMenu();
  botonAbierto = boton;
  const estado = boton.dataset.menuConversacion;
  menu.querySelectorAll("[data-solo]").forEach((e) => { e.hidden = e.dataset.solo !== estado; });
  menu.hidden = false;
  boton.setAttribute("aria-expanded", "true");
  const caja = boton.getBoundingClientRect();
  const ancho = menu.offsetWidth;
  const alto = menu.offsetHeight;
  const izquierda = Math.max(8, Math.min(caja.left, window.innerWidth - ancho - 8));
  const debajo = caja.bottom + 4;
  menu.style.left = `${izquierda}px`;
  menu.style.top = `${debajo + alto > window.innerHeight - 8 ? Math.max(8, caja.top - alto - 4) : debajo}px`;
  elementosVisibles()[0]?.focus();
}

if (barra && menu) {
  barra.addEventListener("click", (evento) => {
    const boton = evento.target.closest("[data-menu-conversacion]");
    if (!boton) return;
    evento.preventDefault();
    if (botonAbierto === boton) {
      cerrarMenu(true);
    } else {
      abrirMenu(boton);
    }
  });

  menu.addEventListener("click", (evento) => {
    const opcion = evento.target.closest("[data-accion-menu]");
    if (!opcion || !botonAbierto) return;
    const { id, titulo } = botonAbierto.dataset;
    cerrarMenu();
    ejecutar(opcion.dataset.accionMenu, id, titulo);
  });

  menu.addEventListener("keydown", (evento) => {
    const items = elementosVisibles();
    const actual = items.indexOf(document.activeElement);
    if (evento.key === "Escape") {
      evento.stopPropagation();
      cerrarMenu(true);
    } else if (evento.key === "ArrowDown") {
      evento.preventDefault();
      items[(actual + 1) % items.length].focus();
    } else if (evento.key === "ArrowUp") {
      evento.preventDefault();
      items[(actual - 1 + items.length) % items.length].focus();
    } else if (evento.key === "Tab") {
      cerrarMenu();
    }
  });

  document.addEventListener("click", (evento) => {
    if (botonAbierto && !menu.contains(evento.target) && !botonAbierto.contains(evento.target)) {
      cerrarMenu();
    }
  });
  window.addEventListener("resize", () => cerrarMenu());
  barra.addEventListener("scroll", () => cerrarMenu(), true);
}

document.querySelectorAll("[data-accion-conversacion]").forEach((boton) => {
  boton.addEventListener("click", () => ejecutar(boton.dataset.accionConversacion, boton.dataset.id, boton.dataset.titulo));
});

export function agregarConversacionAlHistorial(id, titulo) {
  const plantilla = document.getElementById("plantilla-fila-historial");
  const nav = barra?.querySelector("nav");
  if (!plantilla || !nav) return;
  const fila = plantilla.content.firstElementChild.cloneNode(true);
  const enlace = fila.querySelector("a");
  enlace.href = `/app/c/${encodeURIComponent(id)}`;
  enlace.title = titulo;
  enlace.querySelector("[data-titulo]").textContent = titulo;
  const boton = fila.querySelector("[data-menu-conversacion]");
  boton.dataset.id = id;
  boton.dataset.titulo = titulo;
  boton.setAttribute("aria-label", `Opciones de la consulta ${titulo}`);

  nav.querySelectorAll("[aria-current]").forEach((e) => e.removeAttribute("aria-current"));
  const grupos = [...nav.querySelectorAll("section[data-grupo]")];
  const hoy = grupos.find((g) => g.querySelector("h3")?.textContent.trim() === "Hoy");
  if (hoy) {
    hoy.querySelector("ul").prepend(fila);
    return;
  }
  const seccion = document.createElement("section");
  seccion.className = "mb-1";
  seccion.dataset.grupo = "";
  const rotulo = document.createElement("h3");
  rotulo.className = "rotulo-lateral px-2.5 pb-1.5 pt-3";
  rotulo.textContent = "Hoy";
  const ul = document.createElement("ul");
  ul.className = "flex flex-col gap-0.5";
  ul.append(fila);
  seccion.append(rotulo, ul);
  nav.querySelector("div:has(> .rotulo-lateral)")?.remove();
  nav.insertBefore(seccion, nav.querySelector("[data-grupo]"));
}

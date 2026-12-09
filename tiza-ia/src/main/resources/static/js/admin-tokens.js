import { solicitar } from "./api.js";
import { tablaOrdenable } from "./tabla-cliente.js";

const numero = new Intl.NumberFormat("es-CO");
const dinero = new Intl.NumberFormat("es-CO", { style: "currency", currency: "USD", minimumFractionDigits: 2, maximumFractionDigits: 4 });
const fecha = new Intl.DateTimeFormat("es-CO", { dateStyle: "medium", timeStyle: "short", timeZone: "America/Bogota" });
const dia = new Intl.DateTimeFormat("es-CO", { day: "2-digit", month: "short", timeZone: "UTC" });
const estado = document.getElementById("estado-accion");

function anunciar(texto, esError = false) {
  estado.textContent = texto;
  estado.classList.toggle("text-error", esError);
}

function mensajeDe(error) {
  return error.codigo === "SESION_CADUCADA" ? "Tu sesión caducó. Recarga la página para iniciar sesión de nuevo." : error.message;
}

function celda(fila, texto, clases = "") {
  const td = document.createElement("td");
  td.className = `px-4 py-2.5 ${clases}`.trim();
  td.textContent = texto;
  fila.append(td);
  return td;
}

function vacio(cuerpo, columnas, texto) {
  const fila = cuerpo.insertRow();
  const td = celda(fila, texto, "text-center text-ceniza py-8");
  td.colSpan = columnas;
}

const TIPOS = { CONSUMO: "Consulta", RESUMEN: "Resumen de contexto", ASIGNACION: "Tokens adicionales" };

function pintarResumen(r) {
  document.getElementById("kpi-entrada").textContent = numero.format(r.entradaMes);
  document.getElementById("kpi-salida").textContent = numero.format(r.salidaMes);
  document.getElementById("kpi-costo-mes").textContent = dinero.format(r.costoMesUsd);
  document.getElementById("kpi-costo-historico").textContent = dinero.format(r.costoHistoricoUsd);
  document.getElementById("nota-tarifas").textContent =
    `Costos estimados en USD: tokens reales por la tarifa configurada (entrada ${r.tarifaEntradaPorMillon} y salida ${r.tarifaSalidaPorMillon} por millón de tokens). No equivalen a la factura del proveedor.`;
  pintarGrafica(r.porDia);

  const cuerpo = document.getElementById("cuerpo-top");
  cuerpo.replaceChildren();
  if (r.topUsuarios.length === 0) vacio(cuerpo, 5, "Todavía no hay consumo este mes.");
  for (const u of r.topUsuarios) {
    const fila = cuerpo.insertRow();
    fila.className = "border-b border-linea last:border-0";
    celda(fila, u.nombre, "wrap-anywhere");
    celda(fila, numero.format(u.entrada), "text-right tabular-nums");
    celda(fila, numero.format(u.salida), "text-right tabular-nums");
    celda(fila, numero.format(u.movimientos), "text-right tabular-nums");
    celda(fila, dinero.format(u.costoUsd), "text-right tabular-nums");
  }
}

function pintarGrafica(dias) {
  const contenedor = document.getElementById("grafica-dias");
  const sinDatos = document.getElementById("grafica-vacia");
  contenedor.replaceChildren();
  sinDatos.classList.toggle("hidden", dias.length > 0);
  if (dias.length === 0) return;
  const ns = "http://www.w3.org/2000/svg";
  const ancho = Math.max(320, dias.length * 28);
  const alto = 160;
  const maximo = Math.max(...dias.map((d) => d.entrada + d.salida), 1);
  const svg = document.createElementNS(ns, "svg");
  svg.setAttribute("viewBox", `0 0 ${ancho} ${alto + 22}`);
  svg.setAttribute("width", ancho);
  svg.setAttribute("height", alto + 22);
  svg.setAttribute("aria-hidden", "true");
  dias.forEach((d, i) => {
    const x = i * 28 + 4;
    const altoSalida = (d.salida / maximo) * alto;
    const altoEntrada = (d.entrada / maximo) * alto;
    const barra = (y, h, clase) => {
      const r = document.createElementNS(ns, "rect");
      r.setAttribute("x", x);
      r.setAttribute("y", y);
      r.setAttribute("width", 20);
      r.setAttribute("height", Math.max(h, 0));
      r.setAttribute("class", clase);
      const t = document.createElementNS(ns, "title");
      t.textContent = `${dia.format(new Date(`${d.dia}T00:00:00Z`))}: ${numero.format(d.entrada)} de entrada y ${numero.format(d.salida)} de salida`;
      r.append(t);
      svg.append(r);
    };
    barra(alto - altoSalida - altoEntrada, altoEntrada, "fill-verde-bosque");
    barra(alto - altoSalida, altoSalida, "fill-verde-salvia");
    if (i % 3 === 0) {
      const texto = document.createElementNS(ns, "text");
      texto.setAttribute("x", x);
      texto.setAttribute("y", alto + 15);
      texto.setAttribute("class", "fill-ceniza text-[10px]");
      texto.textContent = dia.format(new Date(`${d.dia}T00:00:00Z`));
      svg.append(texto);
    }
  });
  contenedor.append(svg);
  contenedor.setAttribute("aria-label",
    `Tokens por día: máximo ${numero.format(maximo)} en un día; ${numero.format(dias.reduce((a, d) => a + d.entrada + d.salida, 0))} en total. Oscuro: entrada; claro: salida.`);
}

let usuarios = [];
const cuerpoUsuarios = document.getElementById("cuerpo-usuarios");

const tablaUsuarios = tablaOrdenable({
  tabla: cuerpoUsuarios.closest("table"),
  nombre: "cupo por usuario",
  orden: { columna: "consumido", direccion: "desc" },
  columnas: {
    nombre: (u) => u.nombre,
    plan: (u) => u.plan,
    consumido: (u) => u.consumido,
    limite: (u) => (u.plan ? u.limite : null),
    disponible: (u) => (u.plan ? u.disponible : null),
    porcentaje: (u) => (u.plan ? u.porcentaje : null),
    renovacion: (u) => (u.renovacion ? Date.parse(u.renovacion) : null),
  },
  pintarVacio: (cuerpo) => vacio(cuerpo, 8, "Ningún usuario coincide con la búsqueda."),
  pintarFila: pintarFilaUsuario,
});

function pintarUsuarios() {
  tablaUsuarios.poner(usuarios);
}

function pintarFilaUsuario(u) {
  const fila = cuerpoUsuarios.insertRow();
  fila.className = "border-b border-linea last:border-0";
  celda(fila, u.nombre, "wrap-anywhere");
  const plan = celda(fila, u.plan ?? "Sin plan");
  if (u.suspendido) {
    const e = document.createElement("span");
    e.className = "etiqueta etiqueta-alerta ml-1";
    e.textContent = "Suspendido";
    plan.append(e);
  }
  celda(fila, numero.format(u.consumido), "text-right tabular-nums");
  celda(fila, u.plan ? numero.format(u.limite) : "—", "text-right tabular-nums");
  celda(fila, u.plan ? numero.format(u.disponible) : "—", "text-right tabular-nums");
  celda(fila, u.plan ? `${u.porcentaje} %` : "—", "text-right tabular-nums");
  celda(fila, u.renovacion ? fecha.format(new Date(u.renovacion)) : "—");
  const acciones = celda(fila, "", "text-right");
  const boton = document.createElement("button");
  boton.type = "button";
  boton.className = "btn-fantasma min-h-9 py-1";
  boton.textContent = "Conceder tokens";
  boton.setAttribute("aria-label", `Conceder tokens adicionales a ${u.nombre}`);
  boton.disabled = !u.plan;
  boton.title = u.plan ? "" : "El usuario necesita un plan vigente";
  boton.addEventListener("click", () => abrirDialogo(u, boton));
  acciones.append(boton);
}

const cuerpoMovimientos = document.getElementById("cuerpo-movimientos");
const tablaMovimientos = tablaOrdenable({
  tabla: cuerpoMovimientos.closest("table"),
  nombre: "movimientos",
  orden: { columna: "fecha", direccion: "desc" },
  columnas: {
    fecha: ({ movimiento: m }) => Date.parse(m.creado),
    usuario: (x) => x.usuario,
    tipo: ({ movimiento: m }) => TIPOS[m.tipo] ?? m.tipo,
    entrada: ({ movimiento: m }) => (m.tipo === "ASIGNACION" ? null : m.entrada),
    salida: ({ movimiento: m }) => (m.tipo === "ASIGNACION" ? null : m.salida),
    total: ({ movimiento: m }) => m.total,
  },
  pintarVacio: (cuerpo) => vacio(cuerpo, 7, "Todavía no hay movimientos."),
  pintarFila: pintarFilaMovimiento,
});

function pintarMovimientos(lista) {
  tablaMovimientos.poner(lista);
}

function pintarFilaMovimiento({ movimiento: m, usuario }) {
  const cuerpo = cuerpoMovimientos;
  const fila = cuerpo.insertRow();
  fila.className = "border-b border-linea last:border-0";
  celda(fila, fecha.format(new Date(m.creado)), "whitespace-nowrap");
  celda(fila, usuario, "wrap-anywhere");
  celda(fila, TIPOS[m.tipo] ?? m.tipo);
  celda(fila, m.tipo === "ASIGNACION" ? "—" : numero.format(m.entrada), "text-right tabular-nums");
  celda(fila, m.tipo === "ASIGNACION" ? "—" : numero.format(m.salida), "text-right tabular-nums");
  celda(fila, (m.tipo === "ASIGNACION" ? "+" : "") + numero.format(m.total), "text-right tabular-nums");
  const detalle = [m.modelo, m.estimado ? "estimado" : null, m.nota].filter(Boolean).join(" · ");
  celda(fila, detalle || "—", "wrap-anywhere text-ceniza");
}

const dialogo = document.getElementById("dialogo-tokens");
const formulario = document.getElementById("formulario-tokens");
let destino = null;
let disparador = null;

function abrirDialogo(usuario, boton) {
  destino = usuario;
  disparador = boton;
  document.getElementById("destino-tokens").textContent =
    `${usuario.nombre} · plan ${usuario.plan} · cupo actual ${numero.format(usuario.limite)} tokens (${numero.format(usuario.disponible)} disponibles).`;
  document.getElementById("error-tokens").textContent = "";
  formulario.reset();
  dialogo.showModal();
  formulario.elements.tokens.focus();
}

document.getElementById("cancelar-tokens").addEventListener("click", () => dialogo.close());
dialogo.addEventListener("close", () => disparador?.focus());

formulario.addEventListener("submit", async (evento) => {
  evento.preventDefault();
  const cantidad = Number(formulario.elements.tokens.value);
  const error = document.getElementById("error-tokens");
  if (!Number.isInteger(cantidad) || cantidad < 1 || cantidad > 10_000_000) {
    error.textContent = "Indica una cantidad entera entre 1 y 10.000.000.";
    formulario.elements.tokens.focus();
    return;
  }
  try {
    await solicitar("POST", `/api/admin/tokens/usuarios/${destino.usuarioId}/asignar`,
      { tokens: cantidad, nota: formulario.elements.nota.value.trim() });
    dialogo.close();
    anunciar(`Se concedieron ${numero.format(cantidad)} tokens a ${destino.nombre}.`);
    await cargar();
  } catch (e) {
    error.textContent = mensajeDe(e);
  }
});

async function cargar() {
  try {
    const q = encodeURIComponent(buscador.value.trim());
    const [resumen, lista, movimientos] = await Promise.all([
      solicitar("GET", "/api/admin/tokens/resumen"),
      solicitar("GET", `/api/admin/tokens/usuarios?q=${q}`),
      solicitar("GET", "/api/admin/tokens/movimientos"),
    ]);
    pintarResumen(resumen);
    usuarios = lista;
    pintarUsuarios();
    pintarMovimientos(movimientos);
  } catch (e) {
    anunciar(mensajeDe(e), true);
  }
}

const buscador = document.getElementById("buscar-usuario");
let espera = null;
buscador.addEventListener("input", () => {
  clearTimeout(espera);
  espera = setTimeout(async () => {
    try {
      usuarios = await solicitar("GET", `/api/admin/tokens/usuarios?q=${encodeURIComponent(buscador.value.trim())}`);
      pintarUsuarios();
      anunciar(`${usuarios.length} ${usuarios.length === 1 ? "usuario" : "usuarios"} en la lista.`);
    } catch (e) {
      anunciar(mensajeDe(e), true);
    }
  }, 250);
});

cargar();

// Ordenar y paginar en el navegador las tablas que se rellenan con datos ya cargados (p. ej. /admin/tokens).
// Las tablas que vienen del servidor (usuarios, suscripciones, auditoría) usan enlaces y no pasan por aquí.
const TAMANOS = [10, 25, 50];
const colador = new Intl.Collator("es-CO", { sensitivity: "base" });

function comparar(a, b) {
  if (a == null && b == null) return 0;
  if (a == null) return 1; // los vacíos van al final
  if (b == null) return -1;
  return typeof a === "number" && typeof b === "number" ? a - b : colador.compare(String(a), String(b));
}

/**
 * @param tabla       elemento <table> con cabeceras <th data-orden="clave">
 * @param columnas    { clave: (elemento) => valor }: qué valor se compara en cada columna
 * @param pintarFila  (elemento, cuerpo) => void
 * @param pintarVacio (cuerpo) => void: fila que se muestra sin datos
 * @param nombre      nombre accesible de la paginación (p. ej. «usuarios»)
 * @param orden       { columna, direccion } inicial
 */
export function tablaOrdenable({ tabla, columnas, pintarFila, pintarVacio, nombre, orden = {} }) {
  const cuerpo = tabla.tBodies[0];
  const estado = { datos: [], columna: orden.columna ?? Object.keys(columnas)[0], direccion: orden.direccion ?? "asc", pagina: 1, tamano: TAMANOS[0] };

  const pie = document.createElement("div");
  tabla.closest("[role=region]").after(pie);

  for (const th of tabla.querySelectorAll("th[data-orden]")) {
    const clave = th.dataset.orden;
    const boton = document.createElement("button");
    boton.type = "button";
    boton.className = "orden-columna";
    const texto = document.createElement("span");
    texto.textContent = th.textContent.trim();
    const flecha = document.createElement("span");
    flecha.className = "orden-flecha";
    flecha.setAttribute("aria-hidden", "true");
    boton.append(texto, flecha);
    boton.addEventListener("click", () => {
      estado.direccion = estado.columna === clave && estado.direccion === "asc" ? "desc" : "asc";
      estado.columna = clave;
      estado.pagina = 1;
      pintar();
    });
    th.replaceChildren(boton);
  }

  function ordenados() {
    const extraer = columnas[estado.columna];
    const signo = estado.direccion === "desc" ? -1 : 1;
    return [...estado.datos].sort((a, b) => signo * comparar(extraer(a), extraer(b)));
  }

  function pintar() {
    const lista = ordenados();
    const paginas = Math.max(1, Math.ceil(lista.length / estado.tamano));
    estado.pagina = Math.min(Math.max(estado.pagina, 1), paginas);
    const desde = (estado.pagina - 1) * estado.tamano;
    const visibles = lista.slice(desde, desde + estado.tamano);

    cuerpo.replaceChildren();
    if (visibles.length === 0) pintarVacio(cuerpo);
    for (const elemento of visibles) pintarFila(elemento, cuerpo);

    for (const th of tabla.querySelectorAll("th[data-orden]")) {
      const activa = th.dataset.orden === estado.columna;
      th.setAttribute("aria-sort", activa ? (estado.direccion === "desc" ? "descending" : "ascending") : "none");
    }
    pintarPie(lista.length, paginas, desde, visibles.length);
  }

  function enlace(texto, deshabilitado, alPulsar, actual = false, etiqueta = null) {
    const el = document.createElement(deshabilitado ? "span" : "button");
    el.className = "paginacion-enlace" + (deshabilitado ? " desactivado" : "");
    el.textContent = texto;
    if (deshabilitado) el.setAttribute("aria-disabled", "true");
    else el.type = "button";
    if (actual) el.setAttribute("aria-current", "true");
    if (etiqueta) el.setAttribute("aria-label", etiqueta);
    if (!deshabilitado) el.addEventListener("click", alPulsar);
    return el;
  }

  function pintarPie(total, paginas, desde, mostrados) {
    const nav = document.createElement("nav");
    nav.className = "paginacion";
    nav.setAttribute("aria-label", `Paginación de ${nombre}`);
    const resumen = document.createElement("p");
    resumen.className = "text-sm text-ceniza";
    resumen.setAttribute("role", "status");
    resumen.textContent = total === 0 ? "Sin resultados" : `Mostrando ${desde + 1}–${desde + mostrados} de ${total}`;
    const controles = document.createElement("div");
    controles.className = "paginacion-controles";
    const rotulo = document.createElement("span");
    rotulo.className = "text-sm text-ceniza";
    rotulo.textContent = "Filas";
    const filas = document.createElement("div");
    filas.className = "flex gap-1";
    filas.setAttribute("role", "group");
    filas.setAttribute("aria-label", `Filas por página de ${nombre}`);
    for (const t of TAMANOS) {
      filas.append(enlace(String(t), false, () => { estado.tamano = t; estado.pagina = 1; pintar(); },
        t === estado.tamano, `Mostrar ${t} filas por página`));
    }
    const pagina = document.createElement("span");
    pagina.className = "text-sm";
    pagina.textContent = `Página ${estado.pagina} de ${paginas}`;
    controles.append(rotulo, filas,
      enlace("Anterior", estado.pagina <= 1, () => { estado.pagina--; pintar(); }),
      pagina,
      enlace("Siguiente", estado.pagina >= paginas, () => { estado.pagina++; pintar(); }));
    nav.append(resumen, controles);
    pie.replaceChildren(nav);
  }

  return {
    poner(datos) {
      estado.datos = datos;
      estado.pagina = 1;
      pintar();
    },
  };
}

// Renderizador de Markdown mínimo y SEGURO para las respuestas de la IA. Construye nodos del DOM con textContent:
// nunca interpreta HTML (CP-17, CP-18). Admite títulos, párrafos, listas (con anidación), citas, tablas, código,
// separadores, negrita, cursiva, código en línea y enlaces https. Es tolerante con el texto incompleto, porque se
// vuelve a ejecutar sobre el texto acumulado mientras la respuesta se genera.


const REFERENCIA = /\b(?:Ley|Decreto(?: Ley| Legislativo)?|Resoluci[oó]n|Acuerdo|Circular|Directiva|Sentencia|Auto)\s+(?:(?:No\.?|N\.º|n\.º)\s*)?(?:[CTSU]{1,2}-)?\d[\d.\-/]*(?:\s+de\s+\d{4})?/g;
const TITULO_REFERENCIA = "Referencia citada por la IA: verifícala en la fuente oficial antes de actuar.";

/** Cuenta de referencias jurídicas marcadas en el último renderizado (para mostrar la leyenda). */
let referenciasMarcadas = 0;

function crear(etiqueta, clase) {
  const nodo = document.createElement(etiqueta);
  if (clase) nodo.className = clase;
  return nodo;
}

function textoConReferencias(texto, padre) {
  let ultimo = 0;
  for (const coincidencia of texto.matchAll(REFERENCIA)) {
    if (coincidencia.index > ultimo) {
      padre.append(texto.slice(ultimo, coincidencia.index));
    }
    const marca = crear("span", "referencia");
    marca.textContent = coincidencia[0];
    marca.title = TITULO_REFERENCIA;
    padre.append(marca);
    referenciasMarcadas += 1;
    ultimo = coincidencia.index + coincidencia[0].length;
  }
  if (ultimo < texto.length) {
    padre.append(texto.slice(ultimo));
  }
}

const EN_LINEA = /(`+)([^`]+?)\1|\*\*([^*]+?)\*\*|(?<![\p{L}\p{N}_])__([^_]+?)__(?![\p{L}\p{N}_])|\*([^*\s][^*]*?)\*|(?<![\p{L}\p{N}_])_([^_\s][^_]*?)_(?![\p{L}\p{N}_])|\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)/gu;

function enLinea(texto, padre) {
  let ultimo = 0;
  for (const m of texto.matchAll(EN_LINEA)) {
    if (m.index > ultimo) {
      textoConReferencias(texto.slice(ultimo, m.index), padre);
    }
    if (m[2] !== undefined) {
      const codigo = crear("code");
      codigo.textContent = m[2];
      padre.append(codigo);
    } else if (m[3] !== undefined || m[4] !== undefined) {
      const fuerte = crear("strong");
      enLinea(m[3] ?? m[4], fuerte);
      padre.append(fuerte);
    } else if (m[5] !== undefined || m[6] !== undefined) {
      const enfasis = crear("em");
      enLinea(m[5] ?? m[6], enfasis);
      padre.append(enfasis);
    } else {
      const enlace = crear("a");
      enlace.textContent = m[7];
      enlace.href = m[8];
      enlace.rel = "noopener noreferrer nofollow";
      enlace.target = "_blank";
      padre.append(enlace);
    }
    ultimo = m.index + m[0].length;
  }
  if (ultimo < texto.length) {
    textoConReferencias(texto.slice(ultimo), padre);
  }
}

function parrafo(lineas) {
  const p = crear("p");
  lineas.forEach((linea, i) => {
    if (i > 0) p.append(crear("br"));
    enLinea(linea.trim(), p);
  });
  return p;
}

const ES_ITEM = /^(\s*)([-*+]|\d+[.)])\s+(.*)$/;
const ES_TITULO = /^(#{1,6})\s+(.*)$/;
const ES_SEPARADOR_TABLA = /^\s*\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)*\|?\s*$/;
const ES_REGLA = /^\s*([-*_])(\s*\1){2,}\s*$/;

function celdas(linea) {
  let t = linea.trim();
  if (t.startsWith("|")) t = t.slice(1);
  if (t.endsWith("|")) t = t.slice(0, -1);
  return t.split("|").map((c) => c.trim());
}

function tabla(lineas) {
  const envoltorio = crear("div", "tabla-md");
  envoltorio.tabIndex = 0;
  envoltorio.setAttribute("role", "region");
  envoltorio.setAttribute("aria-label", "Tabla de la respuesta");
  const t = crear("table");
  const cabecera = crear("thead");
  const filaCab = crear("tr");
  celdas(lineas[0]).forEach((c) => {
    const th = crear("th");
    th.scope = "col";
    enLinea(c, th);
    filaCab.append(th);
  });
  cabecera.append(filaCab);
  const cuerpo = crear("tbody");
  lineas.slice(2).forEach((linea) => {
    const fila = crear("tr");
    celdas(linea).forEach((c) => {
      const td = crear("td");
      enLinea(c, td);
      fila.append(td);
    });
    cuerpo.append(fila);
  });
  t.append(cabecera, cuerpo);
  envoltorio.append(t);
  return envoltorio;
}

function lista(lineas, desde) {
  const raiz = { nodo: null, sangria: -1 };
  const pila = [];
  let i = desde;
  for (; i < lineas.length; i++) {
    const m = ES_ITEM.exec(lineas[i]);
    if (!m) break;
    const sangria = m[1].replace(/\t/g, "    ").length;
    const ordenada = /\d/.test(m[2]);
    while (pila.length && sangria < pila[pila.length - 1].sangria) pila.pop();
    let actual = pila[pila.length - 1];
    if (!actual || sangria > actual.sangria) {
      const nodo = crear(ordenada ? "ol" : "ul");
      if (actual) actual.ultimoItem.append(nodo);
      else raiz.nodo = raiz.nodo ?? nodo;
      actual = { nodo, sangria, ultimoItem: null };
      pila.push(actual);
    }
    const item = crear("li");
    enLinea(m[3], item);
    actual.nodo.append(item);
    actual.ultimoItem = item;
  }
  return { nodo: raiz.nodo, siguiente: i };
}

export function renderizarMarkdown(texto, contenedor) {
  referenciasMarcadas = 0;
  const lineas = texto.replace(/\r\n?/g, "\n").split("\n");
  const bloques = [];
  let i = 0;
  while (i < lineas.length) {
    const linea = lineas[i];
    if (linea.trim() === "") {
      i += 1;
      continue;
    }
    if (/^\s*```/.test(linea)) {
      const codigo = [];
      i += 1;
      while (i < lineas.length && !/^\s*```/.test(lineas[i])) codigo.push(lineas[i++]);
      i += 1;
      const pre = crear("pre");
      pre.tabIndex = 0;
      const c = crear("code");
      c.textContent = codigo.join("\n");
      pre.append(c);
      bloques.push(pre);
      continue;
    }
    const titulo = ES_TITULO.exec(linea);
    if (titulo) {
      const h = crear(titulo[1].length <= 2 ? "h3" : "h4");
      enLinea(titulo[2].replace(/\s*#+\s*$/, ""), h);
      bloques.push(h);
      i += 1;
      continue;
    }
    if (ES_REGLA.test(linea)) {
      bloques.push(crear("hr"));
      i += 1;
      continue;
    }
    if (/^\s*>/.test(linea)) {
      const cita = [];
      while (i < lineas.length && /^\s*>/.test(lineas[i])) cita.push(lineas[i++].replace(/^\s*>\s?/, ""));
      const bq = crear("blockquote");
      bq.append(parrafo(cita));
      bloques.push(bq);
      continue;
    }
    if (linea.includes("|") && i + 1 < lineas.length && ES_SEPARADOR_TABLA.test(lineas[i + 1]) && lineas[i + 1].includes("-")) {
      const filas = [linea, lineas[i + 1]];
      i += 2;
      while (i < lineas.length && lineas[i].trim() !== "" && lineas[i].includes("|")) filas.push(lineas[i++]);
      bloques.push(tabla(filas));
      continue;
    }
    if (ES_ITEM.test(linea)) {
      const { nodo, siguiente } = lista(lineas, i);
      bloques.push(nodo);
      i = siguiente;
      continue;
    }
    const parrafoLineas = [];
    while (i < lineas.length && lineas[i].trim() !== "" && !/^\s*```/.test(lineas[i]) && !ES_TITULO.test(lineas[i])
      && !ES_ITEM.test(lineas[i]) && !/^\s*>/.test(lineas[i]) && !ES_REGLA.test(lineas[i])) {
      parrafoLineas.push(lineas[i++]);
    }
    bloques.push(parrafo(parrafoLineas));
  }
  contenedor.replaceChildren(...bloques);
  return referenciasMarcadas;
}

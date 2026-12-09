const pestanas = [...document.querySelectorAll("[data-pestana]")];
const paneles = {
  sugerencias: document.getElementById("panel-sugerencias"),
  armar: document.getElementById("panel-armar"),
};
const resumen = document.getElementById("resumen-armar");
const campo = document.getElementById("texto");

function mostrarPestana(nombre) {
  for (const pestana of pestanas) {
    pestana.setAttribute("aria-selected", String(pestana.dataset.pestana === nombre));
  }
  for (const [clave, panel] of Object.entries(paneles)) {
    panel.hidden = clave !== nombre;
  }
}

for (const pestana of pestanas) {
  pestana.addEventListener("click", () => mostrarPestana(pestana.dataset.pestana));
}

function seleccion(grupo) {
  return [...grupo.querySelectorAll('[aria-pressed="true"]')].map((boton) => boton.dataset.etiqueta);
}

function grupoDe(nombre) {
  return document.querySelector(`[data-grupo-armar="${nombre}"]`);
}

function unir(lista) {
  return lista.length > 1 ? `${lista.slice(0, -1).join(", ")} y ${lista[lista.length - 1]}` : lista[0];
}

function redactar() {
  const tipo = seleccion(grupoDe("tipo"))[0] ?? "una situación institucional";
  const quienes = seleccion(grupoDe("quienes"));
  const urgencia = seleccion(grupoDe("urgencia"))[0] ?? "esta semana";
  const participantes = quienes.length ? `que involucra a ${unir(quienes)}` : "sin indicar quiénes participan";
  return `Orientación sobre ${tipo}, ${participantes}. Prioridad: ${urgencia}.`;
}

function actualizar() {
  resumen.textContent = redactar();
}

for (const grupo of document.querySelectorAll("[data-grupo-armar]")) {
  grupo.addEventListener("click", (evento) => {
    const boton = evento.target.closest("button[data-valor]");
    if (!boton) {
      return;
    }
    const activo = boton.getAttribute("aria-pressed") === "true";
    if ("unico" in grupo.dataset) {
      grupo.querySelectorAll("button[data-valor]").forEach((otro) => otro.setAttribute("aria-pressed", "false"));
      boton.setAttribute("aria-pressed", "true");
    } else {
      boton.setAttribute("aria-pressed", String(!activo));
    }
    actualizar();
  });
}

document.getElementById("usar-consulta").addEventListener("click", () => {
  campo.value = `${redactar()}\n\nContexto: `;
  campo.dispatchEvent(new Event("input", { bubbles: true }));
  campo.focus();
  campo.setSelectionRange(campo.value.length, campo.value.length);
});

actualizar();

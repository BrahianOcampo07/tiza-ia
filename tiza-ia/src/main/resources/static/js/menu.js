const botonMenu = document.getElementById("boton-menu");
const barra = document.getElementById("barra-lateral");

let velo = null;

function alternarVelo(abrir) {
  if (abrir && !velo) {
    velo = document.createElement("div");
    velo.className = "fixed inset-x-0 bottom-0 top-15 z-10 bg-black/50 transition-opacity lg:hidden";
    velo.setAttribute("aria-hidden", "true");
    barra.before(velo);
  } else if (!abrir && velo) {
    velo.remove();
    velo = null;
  }
}

function alternarMenu(abrir) {
  alternarVelo(abrir);
  barra.classList.toggle("-translate-x-full", !abrir);
  barra.classList.toggle("invisible", !abrir);
  barra.classList.toggle("translate-x-0", abrir);
  barra.classList.toggle("visible", abrir);
  botonMenu.setAttribute("aria-expanded", String(abrir));
  botonMenu.setAttribute("aria-label", abrir ? "Cerrar menú" : "Abrir menú");
}

if (botonMenu && barra) {
  botonMenu.addEventListener("click", () => alternarMenu(botonMenu.getAttribute("aria-expanded") !== "true"));
  document.addEventListener("keydown", (evento) => {
    if (evento.key === "Escape" && botonMenu.getAttribute("aria-expanded") === "true") {
      alternarMenu(false);
      botonMenu.focus();
    }
  });
  document.addEventListener("click", (evento) => {
    if (botonMenu.getAttribute("aria-expanded") === "true" && !barra.contains(evento.target) && !botonMenu.contains(evento.target)) {
      alternarMenu(false);
    }
  });
}

const botonPlegar = document.getElementById("boton-plegar");
const CLAVE_PLEGADA = "tiza:barra-plegada";

function plegar(plegada) {
  barra.dataset.colapsada = String(plegada);
  botonPlegar.setAttribute("aria-expanded", String(!plegada));
  const texto = plegada ? "Desplegar barra lateral" : "Plegar barra lateral";
  botonPlegar.setAttribute("aria-label", texto);
  botonPlegar.title = texto;
}

if (botonPlegar && barra) {
  try {
    plegar(localStorage.getItem(CLAVE_PLEGADA) === "true");
  } catch (e) {
    // el almacenamiento puede no estar disponible: se ignora
  }
  botonPlegar.addEventListener("click", () => {
    const plegada = barra.dataset.colapsada !== "true";
    plegar(plegada);
    try {
      localStorage.setItem(CLAVE_PLEGADA, String(plegada));
    } catch (e) {
      // el almacenamiento puede no estar disponible: se ignora
    }
  });
}

const buscador = document.getElementById("buscar-consultas");
if (buscador) {
  const normalizar = (t) => t.normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase();
  const sinResultados = document.getElementById("sin-resultados");
  buscador.addEventListener("input", () => {
    const termino = normalizar(buscador.value.trim());
    let coincidencias = 0;
    barra.querySelectorAll("[data-grupo]").forEach((grupo) => {
      let visibles = 0;
      grupo.querySelectorAll("[data-consulta]").forEach((fila) => {
        const coincide = normalizar(fila.querySelector("[data-titulo]").textContent).includes(termino);
        fila.hidden = !coincide;
        if (coincide) visibles += 1;
      });
      grupo.hidden = visibles === 0;
      coincidencias += visibles;
    });
    sinResultados.classList.toggle("hidden", coincidencias > 0 || termino === "");
  });
  buscador.addEventListener("keydown", (evento) => {
    if (evento.key === "Escape" && buscador.value) {
      buscador.value = "";
      buscador.dispatchEvent(new Event("input"));
      evento.stopPropagation();
    }
  });
}

const botonCuenta = document.getElementById("boton-cuenta");
const menuCuenta = document.getElementById("menu-cuenta");

if (botonCuenta && menuCuenta) {
  const elementos = () => [...menuCuenta.querySelectorAll('[role="menuitem"]')];

  function alternarCuenta(abrir, devolverFoco = false) {
    menuCuenta.hidden = !abrir;
    botonCuenta.setAttribute("aria-expanded", String(abrir));
    if (abrir) {
      elementos()[0]?.focus();
    } else if (devolverFoco) {
      botonCuenta.focus();
    }
  }

  botonCuenta.addEventListener("click", () => alternarCuenta(menuCuenta.hidden));
  menuCuenta.addEventListener("keydown", (evento) => {
    const items = elementos();
    const actual = items.indexOf(document.activeElement);
    if (evento.key === "Escape") {
      evento.stopPropagation();
      alternarCuenta(false, true);
    } else if (evento.key === "ArrowDown") {
      evento.preventDefault();
      items[(actual + 1) % items.length].focus();
    } else if (evento.key === "ArrowUp") {
      evento.preventDefault();
      items[(actual - 1 + items.length) % items.length].focus();
    } else if (evento.key === "Tab") {
      alternarCuenta(false);
    }
  });
  document.addEventListener("click", (evento) => {
    if (!menuCuenta.hidden && !menuCuenta.contains(evento.target) && !botonCuenta.contains(evento.target)) {
      alternarCuenta(false);
    }
  });
}

document.addEventListener("keydown", (evento) => {
  if ((evento.ctrlKey || evento.metaKey) && evento.key.toLowerCase() === "k" && !evento.shiftKey && !evento.altKey) {
    evento.preventDefault();
    window.location.assign("/app");
  }
});

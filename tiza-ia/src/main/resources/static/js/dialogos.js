
export function confirmar(titulo, texto, etiquetaBoton, destructivo = false) {
  const dialogo = document.getElementById("dialogo-confirmar");
  return new Promise((resolver) => {
    document.getElementById("confirmar-titulo").textContent = titulo;
    document.getElementById("confirmar-texto").textContent = texto;
    const aceptar = document.getElementById("confirmar-aceptar");
    aceptar.textContent = etiquetaBoton;
    aceptar.classList.toggle("btn-peligro", destructivo);
    aceptar.classList.toggle("btn-primario", !destructivo);
    dialogo.returnValue = "cancelar";
    dialogo.addEventListener("close", () => resolver(dialogo.returnValue === "confirmar"), { once: true });
    dialogo.showModal();
  });
}

/**
 * Pide un nombre en un diálogo modal. `validar(texto)` devuelve un mensaje de error o "" si es válido; el diálogo no se
 * cierra mientras haya un error. Resuelve con el texto limpio, o null si se cancela.
 */
export function pedirNombre(valorActual, validar) {
  const dialogo = document.getElementById("dialogo-renombrar");
  const campo = document.getElementById("renombrar-nombre");
  const error = document.getElementById("renombrar-error");
  return new Promise((resolver) => {
    campo.value = valorActual;
    error.textContent = "";
    campo.removeAttribute("aria-invalid");
    dialogo.returnValue = "cancelar";
    const alEnviar = (evento) => {
      if (evento.submitter?.value !== "confirmar") return;
      const texto = campo.value.trim().replace(/\s+/g, " ");
      const mensaje = validar(texto);
      if (mensaje) {
        evento.preventDefault();
        error.textContent = mensaje;
        campo.setAttribute("aria-invalid", "true");
        campo.focus();
      }
    };
    dialogo.querySelector("form").addEventListener("submit", alEnviar);
    dialogo.addEventListener("close", () => {
      dialogo.querySelector("form").removeEventListener("submit", alEnviar);
      resolver(dialogo.returnValue === "confirmar" ? campo.value.trim().replace(/\s+/g, " ") : null);
    }, { once: true });
    dialogo.showModal();
    campo.select();
  });
}

// Formulario de perfil (pestaña «Cuenta» de la ventana de ajustes). El formulario llega como fragmento del servidor y se
// puede recargar, por eso los eventos se delegan en el documento en lugar de enlazarse a elementos fijos.
import { guardarPerfil } from "./api.js";
import { errorDeInstitucion, errorDeNombre, limpiar } from "./validaciones.js";

function campos(formulario) {
  return [
    { campo: formulario.elements.nombre, mensaje: formulario.querySelector("#error-nombre"), validar: errorDeNombre },
    { campo: formulario.elements.institucion, mensaje: formulario.querySelector("#error-institucion"), validar: errorDeInstitucion },
  ];
}

function mostrarError({ campo, mensaje }, texto) {
  mensaje.textContent = texto;
  if (texto) campo.setAttribute("aria-invalid", "true");
  else campo.removeAttribute("aria-invalid");
}

document.addEventListener("input", (evento) => {
  const formulario = evento.target.closest?.("#formulario-perfil");
  if (!formulario) return;
  const c = campos(formulario).find((x) => x.campo === evento.target);
  if (c && c.campo.hasAttribute("aria-invalid")) mostrarError(c, c.validar(c.campo.value));
});

document.addEventListener("submit", async (evento) => {
  const formulario = evento.target.closest?.("#formulario-perfil");
  if (!formulario) return;
  evento.preventDefault();
  const botonGuardar = formulario.querySelector("#boton-guardar");
  const estado = formulario.querySelector("#estado-perfil");
  estado.textContent = "";
  let primerInvalido = null;
  for (const c of campos(formulario)) {
    const texto = c.validar(c.campo.value);
    mostrarError(c, texto);
    if (texto && !primerInvalido) primerInvalido = c.campo;
  }
  if (primerInvalido) {
    primerInvalido.focus();
    return;
  }
  botonGuardar.disabled = true;
  estado.textContent = "Guardando…";
  try {
    await guardarPerfil(limpiar(formulario.elements.nombre.value), limpiar(formulario.elements.institucion.value));
    estado.textContent = "Cambios guardados.";
  } catch (error) {
    estado.textContent = error.codigo === "SESION_CADUCADA"
      ? "Tu sesión caducó. Recarga la página para iniciar sesión de nuevo."
      : error.message;
  } finally {
    botonGuardar.disabled = false;
  }
});

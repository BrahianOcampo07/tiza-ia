import { solicitar } from "./api.js";
import { errorDeInstitucion, errorDeNombre, limpiar } from "./validaciones.js";

const formulario = document.getElementById("formulario-registro");
const estado = document.getElementById("estado-registro");
const campos = [
  { campo: formulario.elements.nombre, mensaje: document.getElementById("error-nombre"), validar: errorDeNombre },
  { campo: formulario.elements.institucion, mensaje: document.getElementById("error-institucion"), validar: errorDeInstitucion },
];

// El nombre que entrega el proveedor de identidad puede ser un correo o un alias: si no sirve, se pide escribirlo.
if (errorDeNombre(formulario.elements.nombre.value)) {
  formulario.elements.nombre.value = "";
}

formulario.addEventListener("submit", async (evento) => {
  evento.preventDefault();
  let primero = null;
  for (const c of campos) {
    const texto = c.validar(c.campo.value);
    c.mensaje.textContent = texto;
    c.campo.toggleAttribute("aria-invalid", Boolean(texto));
    if (texto) {
      primero ??= c.campo;
    }
  }
  if (primero) {
    primero.focus();
    return;
  }
  const boton = formulario.querySelector('button[type="submit"]');
  boton.disabled = true;
  estado.textContent = "";
  try {
    await solicitar("PUT", "/api/yo", {
      nombre: limpiar(formulario.elements.nombre.value),
      institucion: limpiar(formulario.elements.institucion.value),
    });
    window.location.assign("/app");
  } catch (error) {
    estado.textContent = error.codigo === "SESION_CADUCADA" ? "Tu sesión caducó. Recarga la página." : error.message;
    boton.disabled = false;
  }
});

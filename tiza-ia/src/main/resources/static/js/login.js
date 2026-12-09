const boton = document.getElementById("ver-contrasena");
const campo = document.getElementById("contrasena");
if (boton && campo) {
  boton.addEventListener("click", () => {
    const visible = campo.type === "password";
    campo.type = visible ? "text" : "password";
    boton.setAttribute("aria-pressed", String(visible));
    boton.setAttribute("aria-label", visible ? "Ocultar contraseña" : "Mostrar contraseña");
  });
}

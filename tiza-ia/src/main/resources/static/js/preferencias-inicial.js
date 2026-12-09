// Aplica las preferencias de apariencia ANTES de pintar la página (sin parpadeo). Script clásico y mínimo, a propósito:
// la lectura, el guardado y la interfaz están en preferencias.js y ajustes.js. Las preferencias viven solo en este navegador.
(function () {
  try {
    var p = JSON.parse(localStorage.getItem("tiza:preferencias") || "{}");
    var raiz = document.documentElement;
    if (raiz.hasAttribute("data-sin-tema")) return; // portada y acceso: diseño propio, sin tema
    if (p.texto === "pequeno" || p.texto === "grande") raiz.dataset.texto = p.texto;
    if (p.densidad === "compacta") raiz.dataset.densidad = "compacta";
    if (p.reducirMovimiento === true) raiz.dataset.movimiento = "reducido";
    // Tema: «claro», «oscuro» o «sistema» (por defecto, el del dispositivo).
    var oscuro = p.tema === "oscuro" || (p.tema !== "claro" && window.matchMedia("(prefers-color-scheme: dark)").matches);
    if (oscuro) raiz.dataset.tema = "oscuro";
    // Con «sistema», el tema sigue al dispositivo también mientras la página está abierta.
    window.matchMedia("(prefers-color-scheme: dark)").addEventListener("change", function (e) {
      var actual = JSON.parse(localStorage.getItem("tiza:preferencias") || "{}").tema;
      if (actual === "claro" || actual === "oscuro") return;
      if (e.matches) raiz.dataset.tema = "oscuro";
      else delete raiz.dataset.tema;
    });
  } catch (e) {
    // almacenamiento no disponible o valor dañado: se usan los valores por defecto
  }
})();

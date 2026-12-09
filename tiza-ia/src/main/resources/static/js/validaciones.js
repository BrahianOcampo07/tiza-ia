const NOMBRE = /^[\p{L}\p{M}][\p{L}\p{M} .'’-]*$/u;
const INSTITUCION = /^[\p{L}\p{N}][\p{L}\p{M}\p{N} .,'’&()/°ªº-]*$/u;

export const limpiar = (texto) => texto.trim().replace(/\s+/g, " ");

export function errorDeNombre(crudo) {
  const t = limpiar(crudo);
  if (!t) return "Escribe tu nombre.";
  if (t.length < 2) return "El nombre debe tener al menos 2 letras.";
  if (t.length > 100) return "El nombre admite hasta 100 caracteres.";
  if (!NOMBRE.test(t)) return "El nombre solo puede incluir letras, espacios, punto, apóstrofo y guion.";
  return "";
}

export function errorDeInstitucion(crudo) {
  const t = limpiar(crudo);
  if (!t) return "Escribe el nombre de tu institución educativa.";
  if (t.length < 3) return "La institución debe tener al menos 3 caracteres.";
  if (t.length > 150) return "La institución admite hasta 150 caracteres.";
  if (!INSTITUCION.test(t)) return "La institución solo puede incluir letras, números, espacios y . , ' & ( ) / -";
  return "";
}

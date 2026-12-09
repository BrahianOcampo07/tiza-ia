document.documentElement.classList.add('js');
(() => {
  const $ = (s, r = document) => r.querySelector(s);
  const $$ = (s, r = document) => [...r.querySelectorAll(s)];
  const leer = (c, def) => { try { return JSON.parse(localStorage.getItem(c)) ?? def; } catch { return def; } };
  const guardar = (c, v) => { try { localStorage.setItem(c, JSON.stringify(v)); } catch { /* sin almacenamiento */ } };
  const normalizar = t => t.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();

  const temas = $$('article.tema');
  const orden = ['inicio', ...temas.map(a => a.id)];
  let vistos = new Set(leer('tiza-manual:vistos', []));
  let actual = 'inicio';

  /* Avance */
  function pintarAvance() {
    const n = temas.filter(a => vistos.has(a.id)).length;
    $$('.indice a').forEach(a => a.classList.toggle('visto', vistos.has(a.dataset.tema)));
    $('#avance').max = temas.length;
    $('#avance').value = n;
    $('#avance-texto').textContent = `${n} de ${temas.length} temas vistos`;
  }
  $('#reiniciar').addEventListener('click', () => { vistos = new Set(); guardar('tiza-manual:vistos', []); pintarAvance(); });

  /* Puntos de cada pantalla: la posición viene en atributos de datos. */
  $$('.zona, .pin').forEach(el => {
    el.style.left = `${el.dataset.x}%`;
    el.style.top = `${el.dataset.y}%`;
    if (el.dataset.w) {
      el.style.width = `${el.dataset.w}%`;
      el.style.height = `${el.dataset.h}%`;
    }
  });
  function marcar(pantalla, n) {
    $$('.pin, .punto', pantalla).forEach(b => b.setAttribute('aria-pressed', String(b.dataset.n === n)));
    $$('.zona', pantalla).forEach(z => z.classList.toggle('ver', z.dataset.n === n));
  }
  $$('.pantalla').forEach(pantalla => {
    const guia = $('.guiar', pantalla);
    const total = $$('.punto', pantalla).length;
    let paso = 0;
    const rotular = () => { guia.textContent = paso === 0 ? '▶ Recorrer los puntos' : paso < total ? `Siguiente punto (${paso} de ${total})` : '✓ Terminar recorrido'; };
    pantalla.addEventListener('click', ev => {
      const b = ev.target.closest('.pin, .punto');
      if (!b) return;
      const repetido = b.getAttribute('aria-pressed') === 'true';
      marcar(pantalla, repetido ? '' : b.dataset.n);
      paso = repetido ? 0 : Number(b.dataset.n);
      rotular();
    });
    guia.addEventListener('click', () => {
      paso = paso >= total ? 0 : paso + 1;
      marcar(pantalla, paso ? String(paso) : '');
      rotular();
    });
    const ampliar = () => {
      const img = $('img', pantalla);
      $('#titulo-ampliada').textContent = $('h3', pantalla).textContent;
      const grande = $('#imagen-ampliada');
      grande.src = img.src;
      grande.alt = img.alt;
      grande.width = Math.round(img.getAttribute('width') * (pantalla.classList.contains('movil') ? 1.1 : 1.25));
      $('#ampliada').showModal();
    };
    $('.ampliar', pantalla).addEventListener('click', ampliar);
    $('.lienzo img', pantalla).addEventListener('dblclick', ampliar);
  });
  /* En imágenes pequeñas, separa los números que quedarían encimados. */
  function separarPines() {
    $$('main > .activo .lienzo').forEach(lienzo => {
      const { clientWidth: ancho, clientHeight: alto } = lienzo;
      if (!ancho || !alto) return;
      const pines = $$('.pin', lienzo).map(pin => ({ pin, x: pin.dataset.x * ancho / 100, y: pin.dataset.y * alto / 100 }));
      const radio = 15;
      const dentro = (v, max) => Math.min(Math.max(v, radio), max - radio);
      for (let vuelta = 0; vuelta < 40; vuelta++) {
        pines.forEach((a, i) => pines.slice(i + 1).forEach(b => {
          const dx = b.x - a.x, dy = b.y - a.y, d = Math.hypot(dx, dy);
          if (d >= 2 * radio + 1) return;
          const [ux, uy] = d ? [dx / d, dy / d] : [1, 0];
          const empuje = (2 * radio + 1 - d) / 2;
          a.x -= ux * empuje; a.y -= uy * empuje; b.x += ux * empuje; b.y += uy * empuje;
        }));
        pines.forEach(p => { p.x = dentro(p.x, ancho); p.y = dentro(p.y, alto); });
      }
      pines.forEach(p => { p.pin.style.left = `${p.x / ancho * 100}%`; p.pin.style.top = `${p.y / alto * 100}%`; });
    });
  }
  window.addEventListener('resize', separarPines);
  window.addEventListener('beforeprint', separarPines);

  $('#cerrar-ampliada').addEventListener('click', () => $('#ampliada').close());
  $('#ampliada').addEventListener('click', ev => { if (ev.target === ev.currentTarget) ev.currentTarget.close(); });

  /* Navegación */
  function menu(abierto) {
    document.body.classList.toggle('menu-abierto', abierto);
    $('#abrir-menu').setAttribute('aria-expanded', String(abierto));
  }
  function mostrar(id, enfocar) {
    if (!orden.includes(id)) id = 'inicio';
    actual = id;
    $$('main > section, main > article').forEach(s => s.classList.toggle('activo', s.id === id));
    $$('.indice a').forEach(a => a.dataset.tema === id ? a.setAttribute('aria-current', 'page') : a.removeAttribute('aria-current'));
    const articulo = temas.find(a => a.id === id);
    $('#donde').textContent = articulo ? `${articulo.dataset.grupo} / ${$('h2', articulo).textContent}` : 'Inicio';
    const i = orden.indexOf(id);
    const [ant, sig] = [$('#anterior'), $('#siguiente')];
    ant.style.visibility = i > 0 ? '' : 'hidden';
    sig.style.visibility = i < orden.length - 1 ? '' : 'hidden';
    ant.href = '#' + orden[Math.max(i - 1, 0)];
    sig.href = '#' + orden[Math.min(i + 1, orden.length - 1)];
    $('.pie-tema').hidden = false;
    if (articulo) { vistos.add(id); guardar('tiza-manual:vistos', [...vistos]); }
    pintarAvance();
    menu(false);
    separarPines();
    window.scrollTo({ top: 0, behavior: 'instant' });
    if (enfocar && articulo) $('h2', articulo).focus({ preventScroll: true });
  }
  const desdeHash = () => location.hash.slice(1);
  window.addEventListener('hashchange', () => {
    if (desdeHash() === 'contenido') return;
    $('#buscar').value = '';
    mostrar(desdeHash(), true);
  });
  $('.indice').addEventListener('click', ev => {
    const a = ev.target.closest('a');
    if (a && a.dataset.tema === desdeHash()) { $('#buscar').value = ''; mostrar(a.dataset.tema, true); }
  });
  $('#abrir-menu').addEventListener('click', () => menu(!document.body.classList.contains('menu-abierto')));
  $('#velo').addEventListener('click', () => menu(false));
  document.addEventListener('keydown', ev => {
    if (ev.key === 'Escape') menu(false);
    if (ev.altKey || ev.ctrlKey || ev.metaKey || $('#ampliada').open || ev.target.closest('input')) return;
    const salto = { ArrowRight: 1, ArrowLeft: -1 }[ev.key];
    const destino = salto && orden[orden.indexOf(actual) + salto];
    if (destino) location.hash = destino;
  });

  /* Búsqueda */
  const textos = temas.map(a => ({ a, texto: normalizar(a.textContent) }));
  $('#buscar').addEventListener('input', ev => {
    const palabras = normalizar(ev.target.value).split(/\s+/).filter(Boolean);
    if (!palabras.length) {
      const abierto = document.body.classList.contains('menu-abierto');
      mostrar(actual, false);
      menu(abierto);
      return;
    }
    const enTitulo = ({ a }) => Number(palabras.every(p => normalizar($('h2', a).textContent).includes(p)));
    const hallados = textos.filter(t => palabras.every(p => t.texto.includes(p))).sort((x, y) => enTitulo(y) - enTitulo(x));
    $$('main > section, main > article').forEach(s => s.classList.toggle('activo', s.id === 'resultados'));
    $('.pie-tema').hidden = true;
    $('#resumen-busqueda').textContent = hallados.length ? `${hallados.length} tema(s) encontrados.` : 'No hay temas con esas palabras.';
    $('#lista-resultados').replaceChildren(...hallados.map(({ a }) => {
      const li = document.createElement('li');
      const enlace = document.createElement('a');
      enlace.href = '#' + a.id;
      enlace.append($('h2', a).textContent);
      const donde = document.createElement('small');
      donde.textContent = a.dataset.grupo;
      enlace.append(donde);
      enlace.addEventListener('click', () => { $('#buscar').value = ''; if (desdeHash() === a.id) mostrar(a.id, true); });
      li.append(enlace);
      return li;
    }));
  });
  $('#buscar').addEventListener('keydown', ev => {
    if (ev.key === 'Enter') { menu(false); $('#lista-resultados a')?.focus(); }
  });

  /* Tema claro u oscuro e impresión */
  function aplicarTema(oscuro) {
    document.documentElement.dataset.tema = oscuro ? 'oscuro' : 'claro';
    $('#cambiar-tema').setAttribute('aria-pressed', String(oscuro));
  }
  /* Sin elección propia, sigue el tema elegido en la plataforma y, si no, el del dispositivo. */
  const deLaApp = leer('tiza:preferencias', {}).tema;
  aplicarTema(leer('tiza-manual:oscuro', deLaApp === 'oscuro' || (deLaApp !== 'claro' && matchMedia('(prefers-color-scheme: dark)').matches)));
  $('#cambiar-tema').addEventListener('click', () => {
    const oscuro = document.documentElement.dataset.tema !== 'oscuro';
    aplicarTema(oscuro);
    guardar('tiza-manual:oscuro', oscuro);
  });
  $('#imprimir').addEventListener('click', () => {
    $$('img[loading="lazy"]').forEach(i => i.loading = 'eager');
    $$('.faq details').forEach(d => d.open = true);
    setTimeout(() => window.print(), 300);
  });

  mostrar(desdeHash(), false);
})();

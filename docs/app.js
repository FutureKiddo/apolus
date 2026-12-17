// Apolus · la web: la letra que se enciende palabra a palabra, «Traer listas» de verdad (con la misma lectura de
// enlaces que la app), el botón de descarga según tu aparato y la versión de la última release de GitHub.
(function () {
  'use strict';
  var reducido = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  // ------------------------------------------------------------ la letra de la portada

  var lista = document.getElementById('suena-letra');
  var lineas = lista ? Array.prototype.slice.call(lista.children) : [];
  var LINEA = 3600, HUECO = 400, EMPIEZA = 14000, DURA = 214000;
  lineas.forEach(function (li) {
    var palabras = li.textContent.trim().split(/\s+/);
    li.textContent = '';
    palabras.forEach(function (p, i) {
      var s = document.createElement('span');
      s.className = 'p';
      s.textContent = p + (i < palabras.length - 1 ? ' ' : '');
      li.appendChild(s);
    });
  });
  var t = EMPIEZA + (LINEA + HUECO) * 4 + 200; // empieza en el estribillo
  var parada = false, antes = 0;
  var tiempo = document.getElementById('suena-tiempo');
  var avance = document.getElementById('suena-avance');
  var pausa = document.getElementById('suena-pausa');

  function linea(ms) { return Math.floor((ms - EMPIEZA) / (LINEA + HUECO)); }
  // la ventana enseña la línea de antes y las que caben enteras debajo; las demás no se pintan.
  // Al pasar de línea, las que siguen se deslizan desde donde estaban (FLIP) y la nueva entra desde abajo.
  var ventana = -1;
  function mover(arriba) {
    var antes = new Map();
    lineas.forEach(function (li) { if (!li.classList.contains('fuera')) antes.set(li, li.getBoundingClientRect().top); });
    lineas.forEach(function (li, i) { li.classList.toggle('fuera', i < arriba); });
    var alto = lista.clientHeight, base = lista.getBoundingClientRect().top;
    lineas.forEach(function (li, i) {
      if (i < arriba) return;
      var r = li.getBoundingClientRect();
      if (r.bottom - base > alto + 1) li.classList.add('fuera');
    });
    if (reducido || ventana < 0) return;
    lineas.forEach(function (li) {
      if (li.classList.contains('fuera')) return;
      var a = antes.get(li), ahora = li.getBoundingClientRect().top;
      li.style.transition = 'none';
      li.style.transform = 'translateY(' + (a === undefined ? 24 : a - ahora) + 'px)';
      li.style.opacity = a === undefined ? '0' : '';
    });
    lista.offsetHeight; // fija el punto de partida antes de animar
    lineas.forEach(function (li) { li.style.transition = ''; li.style.transform = ''; li.style.opacity = ''; });
  }
  function pintar() {
    var n = linea(t);
    var dentro = (t - EMPIEZA) - n * (LINEA + HUECO);
    lineas.forEach(function (li, i) {
      li.classList.toggle('ahora', i === n);
      li.classList.toggle('pasada', i < n);
      var ps = li.querySelectorAll('.p');
      ps.forEach(function (p, k) {
        p.classList.toggle('dicha', i < n || (i === n && dentro >= (LINEA / ps.length) * k));
      });
    });
    var arriba = Math.max(0, n - 1);
    if (arriba !== ventana) { mover(arriba); ventana = arriba; }
    var s = Math.floor(t / 1000);
    if (tiempo) tiempo.textContent = Math.floor(s / 60) + ':' + ('0' + (s % 60)).slice(-2);
    if (avance) avance.style.width = (t / DURA * 100).toFixed(2) + '%';
  }
  function paso(ahora) {
    if (!antes) antes = ahora;
    var d = ahora - antes;
    antes = ahora;
    if (!parada) {
      t += d;
      if (linea(t) >= lineas.length) t = EMPIEZA;
      pintar();
    }
    requestAnimationFrame(paso);
  }
  function ir(n) {
    n = Math.max(0, Math.min(lineas.length - 1, n));
    t = EMPIEZA + n * (LINEA + HUECO);
    pintar();
  }
  if (lineas.length) {
    pintar();
    if (reducido) { parada = true; pausa.setAttribute('aria-pressed', 'true'); pausa.setAttribute('aria-label', 'Seguir'); }
    requestAnimationFrame(paso);
    pausa.addEventListener('click', function () {
      parada = !parada;
      pausa.setAttribute('aria-pressed', String(parada));
      pausa.setAttribute('aria-label', parada ? 'Seguir' : 'Pausa');
    });
    document.getElementById('suena-atras').addEventListener('click', function () { ir(linea(t) - 1); });
    document.getElementById('suena-alante').addEventListener('click', function () { ir(linea(t) + 1); });
    lineas.forEach(function (li, i) { li.addEventListener('click', function () { ir(i); }); });
    window.addEventListener('resize', function () { ventana = -1; pintar(); });
  }

  // ------------------------------------------------------------ traer listas (como Traer.servicio de la app)

  var SERVICIOS = [
    { n: 'Spotify', enlace: true, color: '#1ed760', es: function (u) { return /^spotify:/.test(u) || /^https?:\/\/([a-z0-9-]+\.)*(spotify\.com|spotify\.link|spoti\.fi)\//.test(u); } },
    { n: 'YouTube Music', enlace: true, color: '#ff3b4e', es: function (u) { return /^https?:\/\/music\.youtube\.com\//.test(u); } },
    { n: 'YouTube', enlace: true, color: '#ff3b4e', es: function (u) { return /^https?:\/\/([a-z0-9-]+\.)*(youtube\.com|youtu\.be)\//.test(u); } },
    { n: 'Amazon Music', enlace: false, color: '#25d1da', es: function (u) { return /^https?:\/\/([a-z0-9-]+\.)*(music\.amazon\.[a-z.]+|amazon\.[a-z.]+\/music|amzn\.(to|eu))\/?/.test(u) && !(/amzn\./.test(u) && !/music/.test(u)); } },
    { n: 'Apple Music', enlace: false, color: '#fa4d68', es: function (u) { return /^https?:\/\/([a-z0-9-]+\.)*music\.apple\.com\//.test(u); } },
    { n: 'Deezer', enlace: false, color: '#a238ff', es: function (u) { return /^https?:\/\/([a-z0-9-]+\.)*(deezer\.com|deezer\.page\.link|dzr\.page\.link)\//.test(u); } },
    { n: 'Tidal', enlace: false, color: '#e8e8ec', es: function (u) { return /^https?:\/\/([a-z0-9-]+\.)*tidal\.com\//.test(u); } },
    { n: 'SoundCloud', enlace: false, color: '#ff7a1a', es: function (u) { return /^https?:\/\/([a-z0-9-]+\.)*soundcloud\.(com|app\.goo\.gl)\//.test(u); } }
  ];
  function enlaceDe(texto) {
    var m = texto.match(/https?:\/\/\S+/);
    if (m) return m[0].replace(/[.,)»"']+$/, '');
    m = texto.match(/spotify:(playlist|album):[A-Za-z0-9]{22}/);
    return m ? m[0] : null;
  }
  function servicioDe(texto) {
    var u = enlaceDe(texto);
    if (!u) return null;
    u = u.toLowerCase();
    for (var i = 0; i < SERVICIOS.length; i++) if (SERVICIOS[i].es(u)) return SERVICIOS[i];
    return null;
  }
  // las canciones de ejemplo (las mismas de las capturas)
  var CANCIONES = [
    ['Luz de neón', 'Marea Alta', '00-neon'], ['Levante', 'Sol de Cádiz', '01-sol'], ['Estática', 'Nube Roja', '02-rojo'],
    ['Tu jersey', 'Lía Ferrer', '03-pastel'], ['Azotea', 'Los Faroles', '04-noche'], ['Faro', 'Kora', '05-bruma'],
    ['Espejismo', 'Duna Norte', '06-duna'], ['Bicicleta', 'Tarde de Domingo', '07-postal']
  ];
  var campo = document.getElementById('traer-campo');
  var tarjeta = document.querySelector('.traida');
  var que = document.getElementById('traida-que');
  var detalle = document.getElementById('traida-detalle');
  var cuenta = document.getElementById('traida-cuenta');
  var salida = document.getElementById('traida-lista');
  var icono = document.getElementById('traida-icono');
  var ICONO_TRAER = '<svg viewBox="0 0 24 24"><path d="M12 4v11M7.5 10.5 12 15l4.5-4.5M5 20h14"/></svg>';
  var ICONO_CAMARA = '<svg viewBox="0 0 24 24"><path d="M4 8h3l2-3h6l2 3h3v11H4zM12 10.5a3 3 0 1 0 0 6a3 3 0 1 0 0-6z"/></svg>';
  var temporizadores = [];
  function leer() {
    temporizadores.forEach(clearTimeout);
    temporizadores = [];
    salida.textContent = '';
    var s = servicioDe(campo.value);
    tarjeta.style.setProperty('--color-servicio', s ? s.color : '#b9b9c2');
    document.querySelectorAll('.traer-ejemplos button').forEach(function (b) {
      b.setAttribute('aria-pressed', String(!!s && b.textContent === s.n));
    });
    if (!s) {
      icono.innerHTML = ICONO_TRAER;
      que.textContent = enlaceDe(campo.value) ? 'Ese enlace no es de una lista' : 'Pega el enlace de una lista';
      detalle.textContent = 'De Spotify, YouTube Music, YouTube, Amazon Music, Apple Music…';
      cuenta.textContent = '';
      return;
    }
    if (!s.enlace) {
      icono.innerHTML = ICONO_CAMARA;
      que.textContent = 'Traerla desde capturas';
      detalle.textContent = s.n + ' no deja leerla con el enlace';
      cuenta.textContent = 'Haz capturas de la lista y Apolus lee cada canción y su artista';
    } else {
      icono.innerHTML = ICONO_TRAER;
      que.textContent = 'Traer esta lista';
      detalle.textContent = 'Una lista de ' + s.n + ': mírala entrar en tu Biblioteca';
    }
    var n = 0;
    CANCIONES.forEach(function (c, i) {
      temporizadores.push(setTimeout(function () {
        var li = document.createElement('li');
        li.innerHTML = '<img src="media/portadas/' + c[2] + '.webp" width="44" height="44" alt=""><span><b></b><small></small></span>';
        li.querySelector('b').textContent = c[0];
        li.querySelector('small').textContent = c[1];
        salida.appendChild(li);
        n++;
        cuenta.textContent = (s.enlace ? 'De ' + s.n : 'De ' + s.n + ', desde capturas') + ' · ' + n + ' de ' + CANCIONES.length + ' canciones';
      }, reducido ? 0 : 220 + i * 260));
    });
    cuenta.textContent = (s.enlace ? 'De ' + s.n : 'De ' + s.n + ', desde capturas') + ' · 0 de ' + CANCIONES.length + ' canciones';
  }
  if (campo) {
    var espera;
    campo.addEventListener('input', function () { clearTimeout(espera); espera = setTimeout(leer, 250); });
    document.querySelectorAll('.traer-ejemplos button').forEach(function (b) {
      b.addEventListener('click', function () { campo.value = b.getAttribute('data-enlace'); leer(); });
    });
    // se lee al llegar a la vista (para verla entrar)
    if ('IntersectionObserver' in window) {
      var vista = new IntersectionObserver(function (es) {
        if (es[0].isIntersecting) { leer(); vista.disconnect(); }
      }, { threshold: 0.35 });
      vista.observe(tarjeta);
    } else leer();
  }

  // ------------------------------------------------------------ descargar según tu aparato

  var APK = 'https://github.com/FutureKiddo/apolus/releases/latest/download/Apolus-Android.apk';
  var EXE = 'https://github.com/FutureKiddo/apolus/releases/latest/download/Instalar-Apolus-Windows.exe';
  var ua = navigator.userAgent || '';
  var portada = document.getElementById('boton-portada');
  if (/Android/i.test(ua)) { portada.textContent = 'Descargar para Android'; portada.href = APK; }
  else if (/Windows/i.test(ua)) { portada.textContent = 'Descargar para Windows'; portada.href = EXE; }

  // ------------------------------------------------------------ la última versión (GitHub)

  function mb(b) { return (b / 1048576).toFixed(b < 20971520 ? 1 : 0).replace('.', ',') + ' MB'; }
  fetch('https://api.github.com/repos/FutureKiddo/apolus/releases/latest', { headers: { Accept: 'application/vnd.github+json' } })
    .then(function (r) { return r.ok ? r.json() : null; })
    .then(function (j) {
      if (!j) return;
      var v = (j.tag_name || '').replace(/^v/, '');
      if (v) document.querySelectorAll('[data-version]').forEach(function (e) { e.textContent = v; });
      (j.assets || []).forEach(function (a) {
        var tipo = /\.apk$/i.test(a.name) ? 'apk' : /\.exe$/i.test(a.name) ? 'exe' : null;
        if (tipo) document.querySelectorAll('[data-tam="' + tipo + '"]').forEach(function (e) { e.textContent = mb(a.size); });
      });
      if (j.published_at) {
        var f = new Date(j.published_at);
        var fecha = f.toLocaleDateString('es-ES', { day: 'numeric', month: 'long', year: 'numeric' });
        document.querySelectorAll('[data-fecha]').forEach(function (e) { e.textContent = fecha; });
      }
    })
    .catch(function () {});

  // ------------------------------------------------------------ entradas

  var escenario = document.querySelector('.escenario');
  requestAnimationFrame(function () { requestAnimationFrame(function () { escenario.classList.add('abierto'); }); });

  var piezas = [];
  document.querySelectorAll('main > section, .pie').forEach(function (sec) {
    var hijos = sec.querySelectorAll('h2, .portada-frase, .portada-acciones, .traer-pista, .traer-ejemplos, .traer-nota, .parte h3, .parte-fila img, .parte-fila ul, .paso p, .tile, .descargar-cabeza p, .descarga, .descargar-mas, .pregunta h3, .pregunta p, .pie-tile');
    hijos.forEach(function (h, i) {
      if (h.closest('.portada h1')) return;
      h.classList.add('aparece');
      h.style.setProperty('--retraso', Math.min(i % 6, 5) * 75 + 'ms');
      piezas.push(h);
    });
  });
  var barra = document.querySelector('.barra-pasos');
  document.querySelectorAll('.paso').forEach(function (p, i) { p.style.setProperty('--retraso', i * 160 + 'ms'); });
  if ('IntersectionObserver' in window) {
    var obs = new IntersectionObserver(function (es) {
      es.forEach(function (e) {
        if (e.isIntersecting) { e.target.classList.add('visto'); obs.unobserve(e.target); }
      });
    }, { threshold: 0.12, rootMargin: '0px 0px -6% 0px' });
    piezas.forEach(function (p) { obs.observe(p); });
    if (barra) obs.observe(barra);
  } else {
    piezas.forEach(function (p) { p.classList.add('visto'); });
    if (barra) barra.classList.add('visto');
  }
})();

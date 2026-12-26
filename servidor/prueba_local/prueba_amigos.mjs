// Prueba servidor/amigos.sql en un Postgres local (PGlite) imitando a Supabase: esquema auth con auth.uid()
// leyendo request.jwt.claim.sub, roles anon/authenticated y los permisos que da Supabase a lo nuevo.
//
// Cómo: cd servidor/prueba_local && npm install && npm run prueba
import { PGlite } from '@electric-sql/pglite';
import { pgcrypto } from '@electric-sql/pglite/contrib/pgcrypto';
import { readFileSync } from 'node:fs';

const sql = readFileSync(process.argv[2], 'utf8');
// pgcrypto en el esquema «extensions», como en Supabase
const db = new PGlite({ extensions: { pgcrypto } });

await db.exec(`
  create schema extensions;
  create extension pgcrypto schema extensions;
  create role anon nologin;
  create role authenticated nologin;
  create schema auth;
  create table auth.users (id uuid primary key);
  create function auth.uid() returns uuid language sql stable as
    $$ select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
  grant usage on schema auth to anon, authenticated;
  grant execute on function auth.uid() to anon, authenticated;
  grant usage on schema public to anon, authenticated;
  alter default privileges in schema public grant all on tables to anon, authenticated;
  alter default privileges in schema public grant all on sequences to anon, authenticated;
  alter default privileges in schema public grant all on functions to anon, authenticated;
`);
await db.exec(sql);
// dos veces: se tiene que poder volver a ejecutar entero
await db.exec(sql);

const U = {
  movil: '11111111-1111-1111-1111-111111111111',   // tú, en el móvil
  pc: '22222222-2222-2222-2222-222222222222',      // tú, en el PC
  amigo: '33333333-3333-3333-3333-333333333333',   // tu mejor amigo
  otra: '44444444-4444-4444-4444-444444444444',    // otra persona
  intruso: '55555555-5555-5555-5555-555555555555', // alguien que prueba códigos
  nueva: '66666666-6666-6666-6666-666666666666',   // alguien que te pide amistad (para las fotos)
  // juntar dos perfiles tuyos
  j_movil: 'a0000000-0000-0000-0000-000000000001',
  j_tablet: 'a0000000-0000-0000-0000-000000000002',
  j_marta: 'a0000000-0000-0000-0000-000000000003',
  j_nadia: 'a0000000-0000-0000-0000-000000000004',
  j_rafa: 'a0000000-0000-0000-0000-000000000005',
  j_pc: 'a0000000-0000-0000-0000-000000000006',
  j_portatil: 'a0000000-0000-0000-0000-000000000007',
  j_sinfoto: 'a0000000-0000-0000-0000-000000000008',
  j_confoto: 'a0000000-0000-0000-0000-000000000009',
  // cuentas
  k_movil: 'b0000000-0000-0000-0000-000000000001',
  k_tablet: 'b0000000-0000-0000-0000-000000000002',
  k_pc: 'b0000000-0000-0000-0000-000000000003',
  k_amiga: 'b0000000-0000-0000-0000-000000000004',
  k_otro: 'b0000000-0000-0000-0000-000000000005',
  k_casa: 'b0000000-0000-0000-0000-000000000006',
  k_nuevo: 'b0000000-0000-0000-0000-000000000007',
  k_intruso: 'b0000000-0000-0000-0000-000000000008',
  k_intruso2: 'b0000000-0000-0000-0000-000000000009',
  // gustos
  g_movil: 'c0000000-0000-0000-0000-000000000001',
  g_tablet: 'c0000000-0000-0000-0000-000000000002',
  g_otro: 'c0000000-0000-0000-0000-000000000003',
  g_nuevo: 'c0000000-0000-0000-0000-000000000004',
};
for (const id of Object.values(U)) await db.query('insert into auth.users values ($1)', [id]);

let fallos = 0;
let bien = 0;
function ok(cond, que) {
  if (cond) { bien++; console.log('  ok   ' + que); } else { fallos++; console.log('  MAL  ' + que); }
}
async function como(quien, q, params = []) {
  return db.transaction(async (tx) => {
    if (quien === 'anon') await tx.exec(`set local role anon; select set_config('request.jwt.claim.sub', '', true);`);
    else await tx.exec(`set local role authenticated; select set_config('request.jwt.claim.sub', '${U[quien]}', true);`);
    return (await tx.query(q, params)).rows;
  });
}
async function falla(quien, q, params = []) {
  try { await como(quien, q, params); return null; } catch (e) { return e.message; }
}
const uno = async (quien, q, params) => Object.values((await como(quien, q, params))[0])[0];
const ahora = () => Date.now();

console.log('Perfiles');
ok((await uno('movil', `select public.apolus_yo()`)).perfil === null, 'sin perfil: perfil null');
ok((await falla('movil', `select public.apolus_crear('   ')`))?.includes('Pon un nombre'), 'un nombre vacío no vale');
const yo = (await uno('movil', `select public.apolus_crear('Alex', 'Android')`)).perfil;
ok(yo && /^[A-HJ-NP-Z2-9]{6}$/.test(yo.codigo) && yo.nombre === 'Alex' && yo.compartir === true, `perfil creado con código de 6 (${yo.codigo})`);
ok((await uno('movil', `select public.apolus_crear('Otro nombre')`)).perfil.id === yo.id, 'crearlo otra vez devuelve el mismo');
const amigo = (await uno('amigo', `select public.apolus_crear('Hugo', 'Galaxy S24')`)).perfil;
const otra = (await uno('otra', `select public.apolus_crear('Lucía')`)).perfil;
ok(amigo.codigo !== yo.codigo, 'cada perfil con su código');
ok((await falla('anon', `select public.apolus_crear('x')`))?.includes('permission denied'), 'sin sesión no se puede');
ok((await falla('movil', `select * from public.apolus_perfiles`))?.includes('permission denied'), 'las tablas no se leen directamente');
ok((await falla('movil', `update public.apolus_perfiles set nombre = 'x'`))?.includes('permission denied'), 'ni se cambian');
ok((await falla('movil', `select public.apolus_mi_perfil()`))?.includes('permission denied'), 'las ayudas no se llaman desde fuera');
const cambiado = (await uno('movil', `select public.apolus_cambiar(nombre => 'Alex M', color => 500)`)).perfil;
ok(cambiado.nombre === 'Alex M' && cambiado.color === 359, 'cambiar nombre y color (el color se queda en 0..359)');
ok((await falla('movil', `select public.apolus_cambiar(nombre => '  ')`))?.includes('Pon un nombre'), 'no se puede dejar sin nombre');

console.log('El mismo perfil en otro aparato');
const cod = await uno('movil', `select public.apolus_codigo_aparato()`);
ok(/^[A-HJ-NP-Z2-9]{8}$/.test(cod.codigo) && cod.caduca > ahora(), `código de aparato de 8 (${cod.codigo})`);
ok((await uno('pc', `select public.apolus_unir_aparato('ZZZZ2222', 'PC')`)).ok === false, 'un código equivocado no vale');
const unido = await uno('pc', `select public.apolus_unir_aparato($1, 'PC de casa')`, [cod.codigo.toLowerCase().slice(0, 4) + '-' + cod.codigo.slice(4)]);
ok(unido.ok === true && unido.perfil.id === yo.id && unido.aparatos === 2, 'el PC usa tu perfil (en minúsculas y con guion)');
ok((await uno('otra', `select public.apolus_unir_aparato($1)`, [cod.codigo])).ok === false, 'el código solo vale una vez');

console.log('Amigos');
ok((await uno('movil', `select public.apolus_pedir($1)`, [yo.codigo])).error.includes('tu propio'), 'no puedes ser tu propio amigo');
ok((await uno('movil', `select public.apolus_pedir('QQQQQQ')`)).ok === false, 'un código que no existe');
const p1 = await uno('movil', `select public.apolus_pedir($1)`, [amigo.codigo.toLowerCase()]);
ok(p1.ok && p1.estado === 'pedida' && p1.nombre === 'Hugo', 'pides amistad a Hugo');
ok((await uno('pc', `select public.apolus_pedir($1)`, [amigo.codigo])).estado === 'pedida', 'desde el PC sale que ya está pedida');
let lista = await uno('amigo', `select public.apolus_amigos()`);
ok(lista.pedidas.length === 1 && lista.pedidas[0].nombre === 'Alex M' && lista.amigos.length === 0, 'Hugo ve tu solicitud');
ok((await uno('movil', `select public.apolus_amigos()`)).enviadas.length === 1, 'tú la ves en enviadas');
await como('amigo', `select public.apolus_responder($1, true)`, [yo.id]);
lista = await uno('movil', `select public.apolus_amigos()`);
ok(lista.amigos.length === 1 && lista.amigos[0].nombre === 'Hugo' && lista.enviadas.length === 0, 'Hugo acepta: sois amigos');
ok((await uno('pc', `select public.apolus_amigos()`)).amigos.length === 1, 'también desde el PC');
// Lucía te pide; tú pones su código: amigos sin más
await uno('otra', `select public.apolus_pedir($1)`, [yo.codigo]);
ok((await uno('movil', `select public.apolus_pedir($1)`, [otra.codigo])).estado === 'amigos', 'si ella ya te lo había pedido, poner su código os hace amigos');
ok((await uno('otra', `select public.apolus_amigos()`)).amigos.length === 1, 'Lucía te tiene de amigo');
ok((await uno('amigo', `select public.apolus_amigos()`)).amigos.every((a) => a.nombre !== 'Lucía'), 'Hugo no ve a Lucía (no es su amiga)');

console.log('Lo que suena');
const cancion = (pausa = false) => JSON.stringify({ t: 'M.A.I', a: 'Milo J', r: 'abcdefghijk', d: 185000, i: ahora() - 30000, pausa });
await como('movil', `select public.apolus_sonando($1::jsonb)`, [cancion()]);
let deHugo = (await uno('amigo', `select public.apolus_amigos()`)).amigos[0];
ok(deHugo.sonando?.t === 'M.A.I' && deHugo.sonando_en > 0, 'Hugo ve lo que suena en tu móvil');
// el PC (que estaba quieto) manda una pausa: no tapa lo del móvil
await como('pc', `select public.apolus_sonando($1::jsonb)`, [JSON.stringify({ t: 'Otra', a: 'X', d: 1000, i: ahora() - 999999, pausa: true })]);
deHugo = (await uno('amigo', `select public.apolus_amigos()`)).amigos[0];
ok(deHugo.sonando?.t === 'M.A.I' && deHugo.sonando.pausa === false, 'una pausa del PC no tapa lo que suena en el móvil');
// el PC pone algo a sonar: eso sí cambia
await como('pc', `select public.apolus_sonando($1::jsonb)`, [JSON.stringify({ t: 'Niño', a: 'Milo J', d: 211000, i: ahora(), pausa: false })]);
ok((await uno('amigo', `select public.apolus_amigos()`)).amigos[0].sonando.t === 'Niño', 'lo que pones a sonar en el PC sí cambia');
await como('pc', `select public.apolus_sonando($1::jsonb)`, [JSON.stringify({ t: 'Niño', a: 'Milo J', d: 211000, i: ahora(), pausa: true })]);
ok((await uno('amigo', `select public.apolus_amigos()`)).amigos[0].sonando.pausa === true, 'y la pausa del mismo aparato también');
ok((await falla('movil', `select public.apolus_sonando($1::jsonb)`, [JSON.stringify({ t: 'x'.repeat(3000) })]))?.includes('buena forma'), 'algo demasiado grande no entra');
await como('movil', `select public.apolus_resumen($1::jsonb)`, [JSON.stringify({ min: 1234, artistas: [{ n: 'Milo J', ms: 99 }] })]);
const suResumen = (await uno('amigo', `select public.apolus_amigos()`)).amigos[0].resumen;
ok(suResumen?.artistas?.[0]?.n === 'Milo J', 'Hugo ve tu resumen');
ok(suResumen.min === undefined && suResumen.artistas[0].ms === undefined, 'pero sin tus minutos (son solo tuyos)');

console.log('Tu estante y el perfil de un amigo');
const estante = {
  listas: [{ n: 'Gimnasio', k: 'm1', i: 'dibujo:pesa:ffe5486a', m: 42, s: [{ t: 'M.A.I', a: 'Milo J', r: 'abcdefghijk' }, { t: 'Niño', a: 'Milo J' }] }],
  canciones: [{ t: 'M.A.I', a: 'Milo J', v: 48 }],
  discos: [{ t: '111', a: 'Milo J', v: 90, ms: 9000000, s: [{ t: 'M.A.I', a: 'Milo J' }] }],
  artistas: [{ n: 'Milo J', ms: 9000000 }],
  coleccion: { canciones: 812, discos: 64, artistas: 120 },
};
await como('movil', `select public.apolus_estante($1::jsonb)`, [JSON.stringify(estante)]);
let perfilYo = await uno('amigo', `select public.apolus_perfil($1)`, [yo.id]);
ok(perfilYo?.nombre === 'Alex M' && perfilYo.estante?.listas?.[0]?.n === 'Gimnasio' && perfilYo.estante.discos[0].t === '111',
  'Hugo abre tu perfil: ve tus listas y tus discos');
ok(perfilYo.resumen?.artistas?.length === 1 && perfilYo.sonando?.t === 'Niño' && perfilYo.estante_en > 0, 'y lo que suena y tu resumen');
ok(perfilYo.estante.canciones[0].v === undefined && perfilYo.estante.discos[0].v === undefined && perfilYo.estante.discos[0].ms === undefined
  && perfilYo.estante.artistas[0].ms === undefined, 'sin cuántas veces ni cuánto rato');
ok(perfilYo.estante.listas[0].m === 42 && perfilYo.estante.listas[0].s.length === 2 && perfilYo.estante.discos[0].s[0].t === 'M.A.I'
  && perfilYo.estante.coleccion.discos === 64, 'lo demás llega igual (lo que dura cada lista, sus canciones, tu colección)');
ok(perfilYo.desde > 0 && perfilYo.desde <= perfilYo.ahora, 'y desde cuándo sois amigos');
ok((await uno('amigo', `select public.apolus_perfil($1)`, [otra.id])) === null, 'el de Lucía no (no es su amiga)');
const miPerfil = await uno('pc', `select public.apolus_perfil($1)`, [yo.id]);
ok(miPerfil?.estante?.coleccion?.canciones === 812 && miPerfil.desde === null, 'el tuyo lo ves desde el PC (sin «desde»)');
ok((await falla('intruso', `select public.apolus_perfil($1)`, [yo.id]))?.includes('no tiene perfil'), 'sin perfil no se ve ninguno');
ok((await falla('movil', `select public.apolus_estante($1::jsonb)`, [JSON.stringify({ x: 'y'.repeat(510000) })]))?.includes('buena forma'),
  'un estante demasiado grande no entra');
ok((await falla('movil', `select public.apolus_estante('[1,2]'::jsonb)`))?.includes('buena forma'), 'ni algo que no es un estante');
ok((await falla('movil', `select * from public.apolus_estantes`))?.includes('permission denied'), 'la tabla no se lee directamente');

console.log('Sin compartir');
await como('movil', `select public.apolus_cambiar(compartir => false)`);
deHugo = (await uno('amigo', `select public.apolus_amigos()`)).amigos[0];
ok(deHugo.compartir === false && deHugo.sonando === undefined && deHugo.resumen === undefined, 'sin compartir, Hugo solo ve tu nombre');
perfilYo = await uno('amigo', `select public.apolus_perfil($1)`, [yo.id]);
ok(perfilYo.compartir === false && perfilYo.estante === undefined && perfilYo.desde > 0, 'y en tu perfil, ni tus listas');
await como('movil', `select public.apolus_sonando($1::jsonb)`, [cancion()]);
await como('movil', `select public.apolus_resumen($1::jsonb)`, [JSON.stringify({ min: 1 })]);
await como('movil', `select public.apolus_estante($1::jsonb)`, [JSON.stringify(estante)]);
await como('movil', `select public.apolus_cambiar(compartir => true)`);
deHugo = (await uno('amigo', `select public.apolus_amigos()`)).amigos[0];
ok(deHugo.sonando == null && deHugo.resumen == null, 'lo que sonó sin compartir no se guardó');
ok((await uno('amigo', `select public.apolus_perfil($1)`, [yo.id])).estante === null, 'ni tu estante (se borró al dejar de compartir)');
await como('movil', `select public.apolus_estante($1::jsonb)`, [JSON.stringify(estante)]);
ok((await uno('amigo', `select public.apolus_perfil($1)`, [yo.id])).estante?.listas?.length === 1, 'al volver a publicarlo, Hugo lo ve otra vez');

console.log('Fotos');
const jpeg = (n = 2000) => '/9j/' + 'QUJD'.repeat(n / 4) + 'AA==';
ok((await falla('movil', `select public.apolus_poner_foto('hola')`))?.includes('buena forma'), 'algo que no es un JPEG no vale');
ok((await falla('movil', `select public.apolus_poner_foto($1)`, [jpeg(130000)]))?.includes('buena forma'), 'una foto demasiado grande no entra');
const conFoto = (await uno('movil', `select public.apolus_poner_foto($1)`, [jpeg()])).perfil;
ok(conFoto.foto > 0, 'pones tu foto: tu perfil lleva su versión');
ok((await uno('pc', `select public.apolus_yo()`)).perfil.foto === conFoto.foto, 'el PC (mismo perfil) la ve también');
deHugo = (await uno('amigo', `select public.apolus_amigos()`)).amigos.find((a) => a.id === yo.id);
ok(deHugo.foto === conFoto.foto, 'Hugo ve que tienes foto (y cuál)');
ok((await uno('amigo', `select public.apolus_foto($1)`, [yo.id]))?.datos === jpeg(), 'Hugo la descarga');
ok((await falla('intruso', `select public.apolus_foto($1)`, [yo.id]))?.includes('no tiene perfil'), 'sin perfil no se ve ninguna');
const nueva = (await uno('nueva', `select public.apolus_crear('Nerea')`)).perfil;
await uno('nueva', `select public.apolus_poner_foto($1)`, [jpeg(400)]);
await uno('nueva', `select public.apolus_pedir($1)`, [yo.codigo]);
ok((await uno('movil', `select public.apolus_amigos()`)).pedidas[0]?.foto > 0, 'quien te pide amistad sale con su foto');
ok((await uno('movil', `select public.apolus_foto($1)`, [nueva.id]))?.datos === jpeg(400), 'y la puedes ver antes de aceptar');
ok((await uno('nueva', `select public.apolus_amigos()`)).enviadas[0]?.foto === undefined, 'ella no ve si tienes foto hasta que aceptes');
ok((await uno('nueva', `select public.apolus_foto($1)`, [yo.id])) === null, 'ni la descarga');
ok((await uno('otra', `select public.apolus_foto($1)`, [nueva.id])) === null, 'Lucía no ve la de Nerea (no se conocen)');
ok((await uno('movil', `select public.apolus_perfil($1)`, [nueva.id])) === null, 'el perfil de quien te pide amistad no se ve hasta aceptar');
ok((await uno('nueva', `select public.apolus_perfil($1)`, [yo.id])) === null, 'ni ella ve el tuyo');
ok((await uno('amigo', `select public.apolus_poner_foto('')`)).perfil.foto === null, 'quitar la foto (sin tener) no falla');
console.log('Banners');
ok((await falla('movil', `select public.apolus_poner_banner('hola')`))?.includes('buena forma'), 'un banner que no es JPEG no vale');
ok((await falla('movil', `select public.apolus_poner_banner($1)`, [jpeg(410000)]))?.includes('buena forma'), 'ni uno demasiado grande');
const conBanner = (await uno('movil', `select public.apolus_poner_banner($1)`, [jpeg(200000)])).perfil;
ok(conBanner.banner > 0 && (await uno('pc', `select public.apolus_yo()`)).perfil.banner === conBanner.banner, 'pones un banner (grande): tu perfil lleva su versión, también en el PC');
ok((await uno('amigo', `select public.apolus_amigos()`)).amigos.find((a) => a.id === yo.id)?.banner === conBanner.banner, 'Hugo ve que tienes banner');
ok((await uno('amigo', `select public.apolus_perfil($1)`, [yo.id])).banner === conBanner.banner, 'también al abrir tu perfil');
ok((await uno('amigo', `select public.apolus_banner($1)`, [yo.id]))?.datos === jpeg(200000), 'y lo descarga');
ok((await uno('nueva', `select public.apolus_banner($1)`, [yo.id])) === null, 'quien te pide amistad no lo ve');
ok((await uno('movil', `select public.apolus_banner($1)`, [nueva.id])) === null, 'ni tú el suyo (sin banner y sin ser amigos)');
ok((await uno('otra', `select public.apolus_banner($1)`, [amigo.id])) === null, 'ni alguien que no es su amigo');
ok((await falla('movil', `select * from public.apolus_banners`))?.includes('permission denied'), 'la tabla no se lee directamente');
ok((await uno('movil', `select public.apolus_poner_banner(null)`)).perfil.banner === null
  && (await uno('amigo', `select public.apolus_banner($1)`, [yo.id])) === null, 'lo quitas: vuelve tu color');
await uno('movil', `select public.apolus_poner_banner($1)`, [jpeg(1200)]);
const sinFoto = (await uno('movil', `select public.apolus_poner_foto(null)`)).perfil;
ok(sinFoto.foto === null && (await uno('amigo', `select public.apolus_foto($1)`, [yo.id])) === null, 'quitas tu foto: Hugo ya no la tiene');
await uno('movil', `select public.apolus_poner_foto($1)`, [jpeg(800)]);

console.log('Revisar en segundo plano');
const vistoAntes = (await uno('amigo', `select public.apolus_amigos()`)).amigos.find((a) => a.id === yo.id).visto;
await new Promise((r) => setTimeout(r, 30));
await uno('movil', `select public.apolus_amigos(fondo => true)`);
ok((await uno('amigo', `select public.apolus_amigos()`)).amigos.find((a) => a.id === yo.id).visto === vistoAntes, 'mirar en segundo plano no te pone «activo»');
await uno('movil', `select public.apolus_amigos()`);
ok((await uno('amigo', `select public.apolus_amigos()`)).amigos.find((a) => a.id === yo.id).visto > vistoAntes, 'mirarlo tú sí');

console.log('Quitar y salir');
await como('otra', `select public.apolus_quitar($1)`, [yo.id]);
ok((await uno('movil', `select public.apolus_amigos()`)).amigos.length === 1, 'Lucía te quita: te queda Hugo');
await uno('otra', `select public.apolus_pedir($1)`, [amigo.codigo]);
await como('amigo', `select public.apolus_responder($1, false)`, [otra.id]);
ok((await uno('amigo', `select public.apolus_amigos()`)).pedidas.length === 0, 'Hugo rechaza a Lucía');
ok((await falla('intruso', `select public.apolus_responder($1, true)`, [yo.id]))?.includes('no tiene perfil'), 'sin perfil no se responde a nada');
// el intruso prueba códigos de amigo a lo loco
await uno('intruso', `select public.apolus_crear('Intruso')`);
for (let i = 0; i < 20; i++) await uno('intruso', `select public.apolus_pedir('ZZZZ${String(i).padStart(2, '2').replace(/[01]/g, '2')}')`);
ok((await uno('intruso', `select public.apolus_pedir($1)`, [yo.codigo])).error?.includes('Demasiados'), 'después de 20 fallos en una hora, se le para');
// el PC deja el perfil: el móvil sigue
await como('pc', `select public.apolus_salir()`);
ok((await uno('pc', `select public.apolus_yo()`)).perfil === null && (await uno('movil', `select public.apolus_yo()`)).aparatos === 1, 'el PC sale; tu perfil sigue en el móvil');
// un aparato con su propio perfil (sin amigos) se une a otro: el suyo se borra
await uno('pc', `select public.apolus_crear('Perfil de prueba')`);
const cod2 = await uno('movil', `select public.apolus_codigo_aparato()`);
const unido2 = await uno('pc', `select public.apolus_unir_aparato($1)`, [cod2.codigo]);
ok(unido2.ok === true && unido2.perfil.id === yo.id, 'un perfil vacío se cambia por el tuyo al poner el código');
// borrar el perfil entero: Hugo deja de verte
await como('movil', `select public.apolus_salir(true)`);
ok((await uno('amigo', `select public.apolus_amigos()`)).amigos.length === 0, 'borras tu perfil: Hugo ya no te tiene');
ok((await uno('pc', `select public.apolus_yo()`)).perfil === null, 'y el PC se queda sin perfil');
ok((await db.query('select count(*)::int n from public.apolus_fotos where perfil = $1', [yo.id])).rows[0].n === 0, 'y tu foto se borra con él');
ok((await db.query('select count(*)::int n from public.apolus_estantes where perfil = $1', [yo.id])).rows[0].n === 0, 'y tu estante');

console.log('Juntar dos perfiles tuyos');
// «Alex» en el móvil (con foto) y «Alexito» en la tablet: los dos son tuyos
const A = (await uno('j_movil', `select public.apolus_crear('Alex', 'móvil')`)).perfil;
await uno('j_movil', `select public.apolus_poner_foto($1)`, [jpeg(600)]);
const B = (await uno('j_tablet', `select public.apolus_crear('Alexito', 'tablet')`)).perfil;
const L = (await uno('j_marta', `select public.apolus_crear('Marta')`)).perfil;
const N = (await uno('j_nadia', `select public.apolus_crear('Nadia')`)).perfil;
await uno('j_rafa', `select public.apolus_crear('Rafa')`);
// Marta es amiga de Alexito y además le pidió amistad a Alex (sin respuesta)
await uno('j_marta', `select public.apolus_pedir($1)`, [B.codigo]);
await como('j_tablet', `select public.apolus_responder($1, true)`, [L.id]);
await uno('j_marta', `select public.apolus_pedir($1)`, [A.codigo]);
// Alexito le pidió a Nadia y Nadia le pidió a Alex: cada uno había pedido al otro
await uno('j_tablet', `select public.apolus_pedir($1)`, [N.codigo]);
await uno('j_nadia', `select public.apolus_pedir($1)`, [A.codigo]);
// Rafa le pidió a Alexito (sin respuesta)
await uno('j_rafa', `select public.apolus_pedir($1)`, [B.codigo]);
// y Alex y Alexito eran amigos entre ellos
await uno('j_movil', `select public.apolus_pedir($1)`, [B.codigo]);
await como('j_tablet', `select public.apolus_responder($1, true)`, [A.id]);
const desdeMarta = (await uno('j_marta', `select public.apolus_perfil($1)`, [B.id])).desde;

const cA = await uno('j_movil', `select public.apolus_codigo_aparato()`);
const visto = await uno('j_tablet', `select public.apolus_ver_codigo($1)`, [cA.codigo.toLowerCase()]);
ok(visto.ok && visto.id === A.id && visto.nombre === 'Alex' && visto.aparatos === 1 && visto.mismo === false, 'ver un código: de quién es');
ok(visto.foto > 0 && visto.datos === jpeg(600), 'con su foto (aún no es tu amigo: si no, no se vería)');
ok((await uno('j_movil', `select public.apolus_ver_codigo($1)`, [cA.codigo])).mismo === true, 'desde un aparato de ese perfil sale «mismo»');
ok((await uno('j_tablet', `select public.apolus_ver_codigo('ZZZZ2222')`)).ok === false, 'un código equivocado no se ve');
ok((await falla('anon', `select public.apolus_ver_codigo($1)`, [cA.codigo]))?.includes('permission denied'), 'sin sesión, nada');

const junto = await uno('j_tablet', `select public.apolus_unir_aparato($1, 'tablet')`, [cA.codigo]);
ok(junto.ok === true && junto.perfil.id === A.id && junto.perfil.nombre === 'Alex' && junto.aparatos === 2,
  'mirarlo no gastó el código: la tablet (con amigos) se une a «Alex»');
ok((await db.query('select count(*)::int n from public.apolus_perfiles where id = $1', [B.id])).rows[0].n === 0, '«Alexito» se ha juntado con él');
const deA = await uno('j_movil', `select public.apolus_amigos()`);
ok(JSON.stringify(deA.amigos.map((a) => a.nombre).sort()) === '["Marta","Nadia"]',
  `sus amigos pasan a «Alex»; Nadia, que se habían pedido los dos, también (${deA.amigos.map((a) => a.nombre)})`);
ok(deA.pedidas.length === 1 && deA.pedidas[0].nombre === 'Rafa' && deA.enviadas.length === 0, 'y la solicitud de Rafa');
ok(deA.amigos.every((a) => a.id !== A.id && a.id !== B.id), 'ni amigo de sí mismo ni del perfil que ya no está');
const deL = await uno('j_marta', `select public.apolus_amigos()`);
ok(deL.amigos.length === 1 && deL.amigos[0].id === A.id && deL.enviadas.length === 0, 'Marta te ve una sola vez, como «Alex»');
ok((await uno('j_marta', `select public.apolus_perfil($1)`, [A.id]))?.desde === desdeMarta, 'y sois amigos desde el mismo día');
ok((await uno('j_tablet', `select public.apolus_amigos()`)).amigos.length === 2, 'la tablet ve los mismos amigos');
ok((await uno('j_tablet', `select public.apolus_yo()`)).perfil.foto > 0, 'y tu foto');
ok((await uno('j_tablet', `select public.apolus_unir_aparato($1)`, [cA.codigo])).ok === false, 'el código ya no vale otra vez');

// un aparato cuyo perfil está en más aparatos: solo se va él
const X = (await uno('j_pc', `select public.apolus_crear('Casa', 'PC')`)).perfil;
const cX = await uno('j_pc', `select public.apolus_codigo_aparato()`);
await uno('j_portatil', `select public.apolus_unir_aparato($1, 'portátil')`, [cX.codigo]);
await uno('j_rafa', `select public.apolus_pedir($1)`, [X.codigo]);
const cA2 = await uno('j_movil', `select public.apolus_codigo_aparato()`);
const solo = await uno('j_pc', `select public.apolus_unir_aparato($1, 'PC')`, [cA2.codigo]);
ok(solo.ok && solo.perfil.id === A.id && solo.aparatos === 3, 'el PC deja «Casa» y usa «Alex»');
const casa = await uno('j_portatil', `select public.apolus_yo()`);
ok(casa.perfil?.id === X.id && casa.aparatos === 1, '«Casa» sigue en el portátil');
ok((await uno('j_portatil', `select public.apolus_amigos()`)).pedidas.length === 1, 'con su solicitud');
ok((await uno('j_movil', `select public.apolus_amigos()`)).pedidas.length === 1, 'que no pasa a «Alex»');

// un código de tu mismo perfil no cambia nada
const cA3 = await uno('j_movil', `select public.apolus_codigo_aparato()`);
const mismo = await uno('j_tablet', `select public.apolus_unir_aparato($1, 'tablet')`, [cA3.codigo]);
ok(mismo.ok && mismo.perfil.id === A.id && mismo.aparatos === 3, 'un código de tu mismo perfil no cambia nada');
ok((await uno('j_movil', `select public.apolus_amigos()`)).amigos.length === 2, 'ni tus amigos');

// si el perfil nuevo no tiene foto, se queda la del que se junta
const S = (await uno('j_sinfoto', `select public.apolus_crear('Sin foto')`)).perfil;
await uno('j_confoto', `select public.apolus_crear('Con foto')`);
const vF = (await uno('j_confoto', `select public.apolus_poner_foto($1)`, [jpeg(400)])).perfil.foto;
const vB = (await uno('j_confoto', `select public.apolus_poner_banner($1)`, [jpeg(800)])).perfil.banner;
const cS = await uno('j_sinfoto', `select public.apolus_codigo_aparato()`);
const conF = await uno('j_confoto', `select public.apolus_unir_aparato($1)`, [cS.codigo]);
ok(conF.ok && conF.perfil.id === S.id && conF.perfil.nombre === 'Sin foto' && conF.perfil.foto === vF, 'si el otro no tiene foto, se queda la tuya');
ok((await uno('j_sinfoto', `select public.apolus_foto($1)`, [S.id]))?.datos === jpeg(400), 'y se ve desde el otro aparato');
ok((await uno('j_sinfoto', `select public.apolus_yo()`)).perfil.banner === vB
  && (await uno('j_sinfoto', `select public.apolus_banner($1)`, [S.id]))?.datos === jpeg(800), 'su banner también pasa al perfil que se queda');

console.log('Cuentas');
{
  const libre = await uno('k_movil', `select public.apolus_libre('  @Alex.M ')`);
  ok(libre.ok && libre.libre, 'un usuario libre (con @, espacios y mayúsculas)');
  ok(!(await uno('k_movil', `select public.apolus_libre('a')`)).ok, 'un usuario de 1 letra no vale');
  ok(!(await uno('k_movil', `select public.apolus_libre('josé')`)).ok, 'ni con tildes');
  ok((await falla('k_nuevo', `select public.apolus_crear_cuenta('nuevo', 'secreta123')`))?.includes('Pon un nombre'), 'sin perfil, la cuenta pide un nombre');
  ok((await uno('k_nuevo', `select public.apolus_yo()`)).perfil === null, 'y no se queda nada a medias');

  const P = (await uno('k_movil', `select public.apolus_crear('Alex', 'Android')`)).perfil;
  ok((await falla('k_movil', `select public.apolus_crear_cuenta('alex.m', 'corta')`))?.includes('8 caracteres'), 'una contraseña corta no vale');
  const conCuenta = (await uno('k_movil', `select public.apolus_crear_cuenta('Alex.M', 'secreta123')`)).perfil;
  ok(conCuenta.id === P.id && conCuenta.usuario === 'alex.m', 'cuenta creada para tu perfil (en minúsculas)');
  ok((await falla('k_movil', `select public.apolus_crear_cuenta('otra.cosa', 'secreta123')`))?.includes('ya tiene cuenta'), 'una sola cuenta por perfil');
  ok((await falla('k_otro', `select public.apolus_crear_cuenta('ALEX.M', 'otraclave9', 'Otro')`))?.includes('ya lo tiene otra persona'), 'un usuario cogido no se repite');
  ok((await uno('k_otro', `select public.apolus_yo()`)).perfil === null, 'y el que lo intenta no se queda con un perfil a medias');
  ok(!(await uno('k_otro', `select public.apolus_libre('alex.m')`)).libre, 'ya no está libre');
  const clave = await db.query(`select clave from public.apolus_cuentas where usuario = 'alex.m'`);
  ok(clave.rows[0].clave.startsWith('$2a$') && !clave.rows[0].clave.includes('secreta123'), 'la contraseña se guarda como bcrypt');
  ok((await falla('k_movil', `select * from public.apolus_cuentas`))?.includes('permission denied'), 'la tabla de cuentas no se lee');
  ok((await falla('k_movil', `select public.apolus_mover_aparato($1, $2, '')`, [U.k_movil, P.id]))?.includes('permission denied'), 'mover un aparato no se llama desde fuera');

  // la tablet tenía su propio perfil, con una amiga
  const T = (await uno('k_tablet', `select public.apolus_crear('Alex tablet', 'Tablet')`)).perfil;
  const Am = (await uno('k_amiga', `select public.apolus_crear('Sara')`)).perfil;
  await uno('k_amiga', `select public.apolus_pedir($1)`, [T.codigo]);
  await uno('k_tablet', `select public.apolus_responder($1, true)`, [Am.id]);
  const mala = await uno('k_tablet', `select public.apolus_entrar('alex.m', 'mala12345', 'Tablet')`);
  ok(!mala.ok && mala.error.includes('no son correctos'), 'con la contraseña mala no entra');
  ok((await uno('k_tablet', `select public.apolus_yo()`)).perfil.id === T.id, 'y sigue en su perfil');
  const dentro = await uno('k_tablet', `select public.apolus_entrar(' @ALEX.M', 'secreta123', 'Tablet')`);
  ok(dentro.ok && dentro.perfil.id === P.id && dentro.aparatos === 2 && dentro.perfil.usuario === 'alex.m', 'la tablet entra en tu perfil con usuario y contraseña');
  ok((await uno('k_movil', `select public.apolus_amigos()`)).amigos.some((a) => a.id === Am.id), 'su amiga pasa a tu perfil');
  ok((await db.query(`select 1 from public.apolus_perfiles where id = $1`, [T.id])).rows.length === 0, 'y el perfil de la tablet se junta y se borra');
  const pc = await uno('k_pc', `select public.apolus_entrar('alex.m', 'secreta123', 'PC')`);
  ok(pc.ok && pc.perfil.id === P.id && pc.aparatos === 3, 'el PC, sin perfil, entra también');

  // cambiar la contraseña
  ok(!(await uno('k_pc', `select public.apolus_cambiar_clave('mala12345', 'nuevaclave1')`)).ok, 'cambiarla pide la de ahora');
  ok(!(await uno('k_pc', `select public.apolus_cambiar_clave('secreta123', 'corta')`)).ok, 'y una nueva de 8 o más');
  ok((await uno('k_pc', `select public.apolus_cambiar_clave('secreta123', 'nuevaclave1')`)).ok, 'contraseña cambiada');
  ok(!(await uno('k_otro', `select public.apolus_entrar('alex.m', 'secreta123')`)).ok, 'la vieja ya no vale');

  // un perfil con cuenta no se junta ni se borra solo
  const C = (await uno('k_casa', `select public.apolus_crear_cuenta('casa_2', 'clavecasa1', 'Casa', 'PC')`)).perfil;
  const casaFuera = await uno('k_casa', `select public.apolus_entrar('alex.m', 'nuevaclave1', 'PC')`);
  ok(casaFuera.ok && casaFuera.perfil.id === P.id, 'un aparato con cuenta entra en otra');
  ok((await db.query(`select 1 from public.apolus_perfiles where id = $1`, [C.id])).rows.length === 1, 'y su perfil con cuenta se queda (te espera)');
  const vuelta = await uno('k_otro', `select public.apolus_entrar('casa_2', 'clavecasa1', 'Otro')`);
  ok(vuelta.ok && vuelta.perfil.id === C.id && vuelta.aparatos === 1, 'y se puede volver a entrar en él');

  // cerrar sesión en todos: el perfil con cuenta sigue ahí
  for (const q of ['k_movil', 'k_tablet', 'k_pc', 'k_casa']) await como(q, `select public.apolus_salir(false)`);
  ok((await db.query(`select 1 from public.apolus_perfiles where id = $1`, [P.id])).rows.length === 1, 'sin aparatos, tu perfil con cuenta no se borra');
  const otraVez = await uno('k_movil', `select public.apolus_entrar('alex.m', 'nuevaclave1', 'Android')`);
  ok(otraVez.ok && otraVez.perfil.id === P.id && otraVez.aparatos === 1, 'al volver a entrar está todo');
  ok((await uno('k_movil', `select public.apolus_amigos()`)).amigos.some((a) => a.id === Am.id), 'con tus amigos');

  // probar contraseñas a lo loco: 8 fallos en 15 minutos bloquean ese usuario, aunque se cambie de aparato
  for (let i = 0; i < 5; i++) await uno('k_intruso', `select public.apolus_entrar('alex.m', $1)`, ['prueba' + i + 'xx']);
  for (let i = 0; i < 3; i++) await uno('k_intruso2', `select public.apolus_entrar('alex.m', $1)`, ['otra' + i + 'xxxx']);
  const bloqueado = await uno('k_nuevo', `select public.apolus_entrar('alex.m', 'nuevaclave1')`);
  ok(!bloqueado.ok && bloqueado.error.includes('Demasiados'), 'tras 8 fallos, ese usuario espera (aunque la contraseña sea buena)');
  ok((await uno('k_nuevo', `select public.apolus_yo()`)).perfil === null, 'y no entra');
  await db.query(`delete from public.apolus_fallos_cuenta`);
  await db.query(`delete from public.apolus_fallos`);

  // borrar el perfil entero se lleva la cuenta
  await como('k_otro', `select public.apolus_salir(true)`);
  ok((await uno('k_nuevo', `select public.apolus_libre('casa_2')`)).libre, 'borrar el perfil entero libera su usuario');
}

console.log('Gustos');
{
  const G = (await uno('g_movil', `select public.apolus_crear('Dani', 'Android')`)).perfil;
  ok((await uno('g_movil', `select public.apolus_gustos()`)) === null, 'sin gustos todavía: null');
  const d1 = { v: 1, artistas: [{ n: 'Milo J', p: 1 }, { n: 'Trueno', p: 0.95 }], ondas: ['Trap argentino'] };
  const r1 = await uno('g_movil', `select public.apolus_poner_gustos($1::jsonb, $2)`, [JSON.stringify(d1), 1000]);
  ok(r1.cambiado === 1000 && r1.datos.artistas[0].n === 'Milo J', 'se guardan y vuelven');
  const cod = await uno('g_movil', `select public.apolus_codigo_aparato()`);
  ok((await uno('g_tablet', `select public.apolus_unir_aparato($1, 'Tablet')`, [cod.codigo])).ok, 'la tablet se une a tu perfil');
  ok((await uno('g_tablet', `select public.apolus_gustos()`))?.datos?.artistas?.length === 2, 'y ve los mismos gustos');
  const viejo = await uno('g_tablet', `select public.apolus_poner_gustos($1::jsonb, $2)`, [JSON.stringify({ v: 1, artistas: [] }), 500]);
  ok(viejo.cambiado === 1000 && viejo.datos.artistas.length === 2, 'unos más viejos no pisan los nuevos (y vuelven los nuevos)');
  const nuevo = await uno('g_tablet', `select public.apolus_poner_gustos($1::jsonb, $2)`, [JSON.stringify({ v: 1, artistas: [{ n: 'Paulo Londra', p: 0.9 }] }), 2000]);
  ok(nuevo.cambiado === 2000 && (await uno('g_movil', `select public.apolus_gustos()`)).datos.artistas[0].n === 'Paulo Londra', 'unos más nuevos sí, y el móvil los ve');
  await uno('g_otro', `select public.apolus_crear('Otra')`);
  ok((await uno('g_otro', `select public.apolus_gustos()`)) === null, 'otra persona no ve los tuyos');
  ok((await falla('g_nuevo', `select public.apolus_gustos()`))?.includes('no tiene perfil'), 'sin perfil, no hay gustos');
  ok((await falla('anon', `select public.apolus_gustos()`))?.includes('permission denied'), 'sin sesión no se puede');
  ok((await falla('g_movil', `select * from public.apolus_gustos`))?.includes('permission denied'), 'la tabla no se puede leer');
  ok((await falla('g_movil', `select public.apolus_poner_gustos('[1,2]'::jsonb, 3000)`))?.includes('buena forma'), 'unos gustos sin forma no valen');
  ok((await falla('g_movil', `select public.apolus_poner_gustos($1::jsonb, 3000)`, [JSON.stringify({ x: 'a'.repeat(200001) })]))?.includes('buena forma'), 'ni demasiado grandes');
  await como('g_movil', `select public.apolus_salir(true)`);
  ok((await db.query(`select 1 from public.apolus_gustos where perfil = $1`, [G.id])).rows.length === 0, 'borrar el perfil se lleva sus gustos');
}

console.log(`\n${bien} bien, ${fallos} mal`);
process.exit(fallos ? 1 : 0);

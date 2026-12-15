// Prueba servidor/amigos.sql en un Postgres local (PGlite) imitando a Supabase: esquema auth con auth.uid()
// leyendo request.jwt.claim.sub, roles anon/authenticated y los permisos que da Supabase a lo nuevo.
//
// Cómo: cd servidor/prueba_local && npm install && npm run prueba
import { PGlite } from '@electric-sql/pglite';
import { readFileSync } from 'node:fs';

const sql = readFileSync(process.argv[2], 'utf8');
const db = new PGlite();

await db.exec(`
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
const yo = (await uno('movil', `select public.apolus_crear('Dylan', 'Galaxy A57')`)).perfil;
ok(yo && /^[A-HJ-NP-Z2-9]{6}$/.test(yo.codigo) && yo.nombre === 'Dylan' && yo.compartir === true, `perfil creado con código de 6 (${yo.codigo})`);
ok((await uno('movil', `select public.apolus_crear('Otro nombre')`)).perfil.id === yo.id, 'crearlo otra vez devuelve el mismo');
const amigo = (await uno('amigo', `select public.apolus_crear('Hugo', 'Galaxy S24')`)).perfil;
const otra = (await uno('otra', `select public.apolus_crear('Lucía')`)).perfil;
ok(amigo.codigo !== yo.codigo, 'cada perfil con su código');
ok((await falla('anon', `select public.apolus_crear('x')`))?.includes('permission denied'), 'sin sesión no se puede');
ok((await falla('movil', `select * from public.apolus_perfiles`))?.includes('permission denied'), 'las tablas no se leen directamente');
ok((await falla('movil', `update public.apolus_perfiles set nombre = 'x'`))?.includes('permission denied'), 'ni se cambian');
ok((await falla('movil', `select public.apolus_mi_perfil()`))?.includes('permission denied'), 'las ayudas no se llaman desde fuera');
const cambiado = (await uno('movil', `select public.apolus_cambiar(nombre => 'Dylan M', color => 500)`)).perfil;
ok(cambiado.nombre === 'Dylan M' && cambiado.color === 359, 'cambiar nombre y color (el color se queda en 0..359)');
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
ok(lista.pedidas.length === 1 && lista.pedidas[0].nombre === 'Dylan M' && lista.amigos.length === 0, 'Hugo ve tu solicitud');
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
ok((await uno('amigo', `select public.apolus_amigos()`)).amigos[0].resumen?.min === 1234, 'Hugo ve tu resumen');

console.log('Sin compartir');
await como('movil', `select public.apolus_cambiar(compartir => false)`);
deHugo = (await uno('amigo', `select public.apolus_amigos()`)).amigos[0];
ok(deHugo.compartir === false && deHugo.sonando === undefined && deHugo.resumen === undefined, 'sin compartir, Hugo solo ve tu nombre');
await como('movil', `select public.apolus_sonando($1::jsonb)`, [cancion()]);
await como('movil', `select public.apolus_resumen($1::jsonb)`, [JSON.stringify({ min: 1 })]);
await como('movil', `select public.apolus_cambiar(compartir => true)`);
deHugo = (await uno('amigo', `select public.apolus_amigos()`)).amigos[0];
ok(deHugo.sonando == null && deHugo.resumen == null, 'lo que sonó sin compartir no se guardó');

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
ok((await uno('amigo', `select public.apolus_poner_foto('')`)).perfil.foto === null, 'quitar la foto (sin tener) no falla');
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

console.log(`\n${bien} bien, ${fallos} mal`);
process.exit(fallos ? 1 : 0);

-- Apolus · amigos: ver lo que escuchan tus amigos (y ellos lo tuyo).
--
-- Cada aparato entra en Supabase de forma anónima (sin correo ni contraseña).
-- Un PERFIL es una persona: su nombre, su código de amigo (6 letras, el que
-- pasas a tus amigos), lo que suena ahora y un resumen de lo que más escucha.
-- Varios aparatos de la misma persona (móvil, PC, tablet) comparten perfil:
-- uno da un código de 8 letras (10 minutos, un solo uso) y el otro lo pone.
-- Si el que lo pone ya tenía su propio perfil y era su último aparato, ese
-- perfil se junta con el del código: sus amigos y solicitudes pasan con él.
--
-- Cuentas (opcional): un usuario y una contraseña para tu perfil. Con ellos,
-- cualquier aparato entra en tu perfil sin tener el otro a mano (como con el
-- código de 8 letras). La contraseña solo se guarda como bcrypt (pgcrypto): no
-- se puede leer, ni desde aquí. Un perfil con cuenta no se borra solo al
-- quedarse sin aparatos: te espera hasta que vuelvas a entrar.
--
-- Amistades: A pone el código de B → solicitud; B la acepta (o pone el de A)
-- → amigos. Cualquiera de los dos la puede quitar.
--
-- Nadie lee ni escribe en las tablas directamente: solo con las funciones de
-- abajo, que miran quién es cada uno. Un amigo solo ve tu nombre, tu color y,
-- si tienes «Compartir lo que escucho» encendido, lo que suena, tu resumen y
-- tu estante (tus listas, los discos y artistas que más escuchas), que va
-- aparte porque es grande y solo se pide al abrir tu perfil.
--
-- Se puede volver a ejecutar entero.

-- ---------------------------------------------------------------- tablas

create table if not exists public.apolus_perfiles (
  id uuid primary key default gen_random_uuid(),
  codigo text not null unique,
  nombre text not null check (char_length(nombre) between 1 and 40),
  -- el tono del círculo con tus iniciales (0 a 359)
  color smallint not null default 0 check (color between 0 and 359),
  compartir boolean not null default true,
  -- {t, a, r?, p?, d, i, pausa}: título, artista, vídeo de YouTube, portada, duración (ms),
  -- cuándo empezó (ms desde 1970, ya restado lo que llevaba) y si está en pausa
  sonando jsonb,
  sonando_de uuid,
  sonando_en timestamptz,
  -- {min, distintas, artistas: [{n, ms}], canciones: [{t, a, r?, p?, v}], recientes: [{t, a, r?, p?, u}]}
  resumen jsonb,
  resumen_en timestamptz,
  creado timestamptz not null default now(),
  visto timestamptz not null default now()
);

create table if not exists public.apolus_aparatos (
  usuario uuid primary key references auth.users (id) on delete cascade,
  perfil uuid not null references public.apolus_perfiles (id) on delete cascade,
  nombre text not null default '',
  creado timestamptz not null default now()
);
create index if not exists apolus_aparatos_perfil on public.apolus_aparatos (perfil);

create table if not exists public.apolus_amistades (
  de uuid not null references public.apolus_perfiles (id) on delete cascade,
  para uuid not null references public.apolus_perfiles (id) on delete cascade,
  aceptada boolean not null default false,
  creada timestamptz not null default now(),
  primary key (de, para),
  check (de <> para)
);
create index if not exists apolus_amistades_para on public.apolus_amistades (para);
-- cuándo se aceptó (para «Amigos desde…»); las de antes no lo tienen: vale «creada»
alter table public.apolus_amistades add column if not exists aceptada_en timestamptz;

-- para usar el mismo perfil en otro aparato
create table if not exists public.apolus_codigos (
  codigo text primary key,
  perfil uuid not null references public.apolus_perfiles (id) on delete cascade,
  caduca timestamptz not null
);

-- códigos equivocados (para que nadie pruebe códigos a lo loco)
create table if not exists public.apolus_fallos (
  usuario uuid not null,
  en timestamptz not null default now()
);
create index if not exists apolus_fallos_usuario on public.apolus_fallos (usuario, en);

-- Tu foto de perfil (opcional): un JPEG cuadrado pequeño, en base64, aparte para no
-- mandarla en cada lista. apolus_perfiles.foto es su versión (cuándo cambió, en ms):
-- si no ha cambiado, cada aparato usa la que ya tiene guardada.
alter table public.apolus_perfiles add column if not exists foto bigint;
create table if not exists public.apolus_fotos (
  perfil uuid primary key references public.apolus_perfiles (id) on delete cascade,
  datos text not null check (char_length(datos) <= 120000),
  cambiada timestamptz not null default now()
);

-- Tu banner (opcional): una foto ancha (JPEG 2:1, en base64) arriba de tu perfil, en vez de tu color. Como la foto:
-- aparte, y apolus_perfiles.banner es su versión (cuándo cambió, en ms). Solo lo ven tus amigos y tú.
alter table public.apolus_perfiles add column if not exists banner bigint;
create table if not exists public.apolus_banners (
  perfil uuid primary key references public.apolus_perfiles (id) on delete cascade,
  datos text not null check (char_length(datos) <= 400000),
  cambiado timestamptz not null default now()
);

-- Tu estante: lo que enseñas en tu perfil, aparte de lo de cada lista de amigos (es grande y solo
-- se pide al abrir tu perfil). Solo con «Compartir lo que escucho» encendido.
-- {listas: [{n, k, d?, i?, m?, s: [{t, a, r?, p?}]}],                 tus listas y sus canciones
--  canciones: [{t, a, r?, p?, v}],                                  las que más pones
--  discos: [{t, a, p?, v, ms, s: [{t, a, r?}]}],                     los discos que más escuchas
--  artistas: [{n, ms, p?}],                                         y tus artistas
--  coleccion: {canciones, discos, artistas}}                        lo que tienes
create table if not exists public.apolus_estantes (
  perfil uuid primary key references public.apolus_perfiles (id) on delete cascade,
  datos jsonb not null,
  cambiado timestamptz not null default now()
);

-- Tu cuenta: tu usuario (en minúsculas, único) y tu contraseña (bcrypt). Una por perfil.
create table if not exists public.apolus_cuentas (
  perfil uuid primary key references public.apolus_perfiles (id) on delete cascade,
  usuario text not null unique check (usuario ~ '^[a-z0-9._]{3,24}$'),
  clave text not null,
  creada timestamptz not null default now(),
  cambiada timestamptz not null default now()
);

-- contraseñas equivocadas por usuario (además de por aparato: cambiar de aparato no da más intentos)
create table if not exists public.apolus_fallos_cuenta (
  usuario text not null,
  en timestamptz not null default now()
);
create index if not exists apolus_fallos_cuenta_usuario on public.apolus_fallos_cuenta (usuario, en);

-- ---------------------------------------------------------------- ayudas (no se llaman desde fuera)

create or replace function public.apolus_mi_perfil() returns uuid
language sql stable security definer set search_path = '' as $$
  select a.perfil from public.apolus_aparatos a where a.usuario = (select auth.uid());
$$;

-- Letras y números sin los que se confunden (0/O, 1/I).
create or replace function public.apolus_letras(n int) returns text
language sql volatile set search_path = '' as $$
  select string_agg(substr('ABCDEFGHJKLMNPQRSTUVWXYZ23456789', 1 + floor(random() * 32)::int, 1), '')
  from generate_series(1, n);
$$;

-- «k7q-m2x » → «K7QM2X»
create or replace function public.apolus_normal(codigo text) returns text
language sql immutable set search_path = '' as $$
  select upper(regexp_replace(coalesce(codigo, ''), '[^A-Za-z0-9]', '', 'g'));
$$;

-- Si lo que suena sigue sonando (no está en pausa y no ha acabado hace más de 2 minutos).
create or replace function public.apolus_vivo(s jsonb) returns boolean
language sql stable set search_path = '' as $$
  select s is not null
    and jsonb_typeof(s -> 'i') = 'number'
    and coalesce((s ->> 'pausa')::boolean, false) = false
    and (s ->> 'i')::numeric + coalesce(case when jsonb_typeof(s -> 'd') = 'number' then (s ->> 'd')::numeric end, 0) + 120000
        > extract(epoch from now()) * 1000;
$$;

create or replace function public.apolus_demasiados(yo uuid, maximo int) returns boolean
language sql stable security definer set search_path = '' as $$
  select count(*) >= maximo from public.apolus_fallos f where f.usuario = yo and f.en > now() - interval '1 hour';
$$;

-- «  @Alex.M » → «alex.m»
create or replace function public.apolus_usuario(u text) returns text
language sql immutable set search_path = '' as $$
  select lower(regexp_replace(trim(coalesce(u, '')), '^@', ''));
$$;

-- Demasiadas contraseñas equivocadas: 10 en una hora desde este aparato, u 8 en 15 minutos para ese usuario.
create or replace function public.apolus_demasiadas_claves(yo uuid, u text) returns boolean
language sql stable security definer set search_path = '' as $$
  select public.apolus_demasiados(yo, 10)
      or (select count(*) >= 8 from public.apolus_fallos_cuenta f where f.usuario = u and f.en > now() - interval '15 minutes');
$$;

-- ---------------------------------------------------------------- tu perfil

-- Tu perfil (o perfil: null si este aparato aún no tiene).
create or replace function public.apolus_yo() returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  p public.apolus_perfiles;
begin
  if (select auth.uid()) is null then raise exception 'Sin sesión'; end if;
  select * into p from public.apolus_perfiles x where x.id = public.apolus_mi_perfil();
  if not found then return jsonb_build_object('perfil', null); end if;
  update public.apolus_perfiles x set visto = now() where x.id = p.id;
  return jsonb_build_object(
    'perfil', jsonb_build_object('id', p.id, 'codigo', p.codigo, 'nombre', p.nombre, 'color', p.color, 'compartir', p.compartir,
                                 'foto', p.foto, 'banner', p.banner,
                                 'usuario', (select k.usuario from public.apolus_cuentas k where k.perfil = p.id)),
    'aparatos', (select count(*) from public.apolus_aparatos a where a.perfil = p.id)
  );
end $$;

-- Crea tu perfil con este aparato dentro. Si ya tienes uno, lo devuelve tal cual.
create or replace function public.apolus_crear(nombre text, aparato text default '') returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  yo uuid := (select auth.uid());
  pid uuid := public.apolus_mi_perfil();
  limpio text := left(trim(coalesce(nombre, '')), 40);
  c text;
begin
  if yo is null then raise exception 'Sin sesión'; end if;
  if pid is null then
    if limpio = '' then raise exception 'Pon un nombre'; end if;
    loop
      c := public.apolus_letras(6);
      exit when not exists (select 1 from public.apolus_perfiles x where x.codigo = c);
    end loop;
    insert into public.apolus_perfiles (codigo, nombre, color) values (c, limpio, floor(random() * 360)::int) returning id into pid;
    insert into public.apolus_aparatos (usuario, perfil, nombre) values (yo, pid, left(coalesce(aparato, ''), 40));
  end if;
  return public.apolus_yo();
end $$;

-- Cambia tu nombre, tu color o si compartes lo que escuchas (lo que vaya en null se queda igual).
create or replace function public.apolus_cambiar(nombre text default null, compartir boolean default null, color int default null)
returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  pid uuid := public.apolus_mi_perfil();
begin
  if pid is null then raise exception 'Este aparato no tiene perfil'; end if;
  if nombre is not null and trim(nombre) = '' then raise exception 'Pon un nombre'; end if;
  update public.apolus_perfiles x set
    nombre = coalesce(left(trim(apolus_cambiar.nombre), 40), x.nombre),
    compartir = coalesce(apolus_cambiar.compartir, x.compartir),
    color = coalesce(least(greatest(apolus_cambiar.color, 0), 359), x.color),
    -- sin compartir no se guarda lo que suena ni tu resumen
    sonando = case when coalesce(apolus_cambiar.compartir, x.compartir) then x.sonando end,
    resumen = case when coalesce(apolus_cambiar.compartir, x.compartir) then x.resumen end,
    visto = now()
  where x.id = pid;
  -- ni tu estante
  if apolus_cambiar.compartir = false then
    delete from public.apolus_estantes x where x.perfil = pid;
  end if;
  return public.apolus_yo();
end $$;

-- Un código para usar tu perfil en otro aparato (8 letras, 10 minutos, un solo uso).
create or replace function public.apolus_codigo_aparato() returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  pid uuid := public.apolus_mi_perfil();
  c text;
  hasta timestamptz := now() + interval '10 minutes';
begin
  if pid is null then raise exception 'Este aparato no tiene perfil'; end if;
  delete from public.apolus_codigos x where x.perfil = pid or x.caduca < now();
  loop
    c := public.apolus_letras(8);
    exit when not exists (select 1 from public.apolus_codigos x where x.codigo = c);
  end loop;
  insert into public.apolus_codigos (codigo, perfil, caduca) values (c, pid, hasta);
  return jsonb_build_object('codigo', c, 'caduca', floor(extract(epoch from hasta) * 1000));
end $$;

-- De quién es un código de aparato, sin gastarlo: para preguntar antes de unir este aparato a ese perfil.
-- {ok, error?, id, nombre, color, foto, datos (la foto, para verla), aparatos, mismo (ya es el tuyo)}, sin dar
-- error (los intentos fallidos se quedan apuntados, como al unirse).
create or replace function public.apolus_ver_codigo(codigo text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  yo uuid := (select auth.uid());
  c text := public.apolus_normal(codigo);
  p public.apolus_perfiles;
begin
  if yo is null then raise exception 'Sin sesión'; end if;
  if public.apolus_demasiados(yo, 10) then
    return jsonb_build_object('ok', false, 'error', 'Demasiados intentos. Espera un rato y vuelve a probar.');
  end if;
  select x.* into p from public.apolus_perfiles x join public.apolus_codigos k on k.perfil = x.id
  where k.codigo = c and k.caduca > now();
  if not found then
    insert into public.apolus_fallos (usuario) values (yo);
    return jsonb_build_object('ok', false, 'error', 'Ese código no vale o ya ha caducado.');
  end if;
  return jsonb_build_object(
    'ok', true, 'id', p.id, 'nombre', p.nombre, 'color', p.color, 'foto', p.foto,
    'datos', (select f.datos from public.apolus_fotos f where f.perfil = p.id),
    'aparatos', (select count(*) from public.apolus_aparatos a where a.perfil = p.id),
    'mismo', p.id is not distinct from public.apolus_mi_perfil()
  );
end $$;

-- Este aparato ([yo]) pasa al perfil [destino] (con el código de 8 letras o con tu cuenta). Si ya tenía su propio perfil:
--  · y ese perfil está también en otros aparatos, o tiene cuenta, se queda como está (este aparato solo se va);
--  · si era su último aparato (y no tiene cuenta), ese perfil se junta con el nuevo: sus amigos y sus solicitudes pasan
--    al nuevo (si alguien está en los dos, una sola amistad: aceptada si lo estaba en alguno o si cada uno había pedido
--    al otro; la que hubiera entre los dos perfiles, fuera) y, si el nuevo no tiene foto, también la suya. Luego se borra.
create or replace function public.apolus_mover_aparato(yo uuid, destino uuid, aparato text) returns void
language plpgsql security definer set search_path = '' as $$
declare
  antes uuid := (select a.perfil from public.apolus_aparatos a where a.usuario = yo);
  m public.apolus_amistades;
  n public.apolus_amistades;
  otro uuid;
begin
  if antes is not null and antes <> destino
     and not exists (select 1 from public.apolus_aparatos a where a.perfil = antes and a.usuario <> yo)
     and not exists (select 1 from public.apolus_cuentas k where k.perfil = antes) then
    -- era el último aparato de su perfil: ese perfil se junta con el nuevo
    for m in select * from public.apolus_amistades x where x.de = antes or x.para = antes loop
      otro := case when m.de = antes then m.para else m.de end;
      delete from public.apolus_amistades x where x.de = m.de and x.para = m.para;
      -- los dos perfiles eran amigos entre ellos (los dos son tuyos)
      continue when otro = destino;
      select * into n from public.apolus_amistades x
      where (x.de = destino and x.para = otro) or (x.de = otro and x.para = destino);
      if found then
        if not n.aceptada and (m.aceptada or (m.de = antes) <> (n.de = destino)) then
          update public.apolus_amistades x set aceptada = true,
            aceptada_en = case when m.aceptada then coalesce(m.aceptada_en, m.creada) else now() end
          where x.de = n.de and x.para = n.para;
        end if;
      else
        insert into public.apolus_amistades (de, para, aceptada, creada, aceptada_en)
        values (case when m.de = antes then destino else m.de end, case when m.para = antes then destino else m.para end,
                m.aceptada, m.creada, m.aceptada_en);
      end if;
    end loop;
    if not exists (select 1 from public.apolus_fotos f where f.perfil = destino) then
      update public.apolus_fotos f set perfil = destino where f.perfil = antes;
      if found then
        update public.apolus_perfiles x set foto = (select y.foto from public.apolus_perfiles y where y.id = antes) where x.id = destino;
      end if;
    end if;
    if not exists (select 1 from public.apolus_banners b where b.perfil = destino) then
      update public.apolus_banners b set perfil = destino where b.perfil = antes;
      if found then
        update public.apolus_perfiles x set banner = (select y.banner from public.apolus_perfiles y where y.id = antes) where x.id = destino;
      end if;
    end if;
    delete from public.apolus_perfiles x where x.id = antes;
  end if;
  insert into public.apolus_aparatos (usuario, perfil, nombre) values (yo, destino, left(coalesce(aparato, ''), 40))
  on conflict (usuario) do update set perfil = excluded.perfil, nombre = excluded.nombre;
end $$;

-- Este aparato pasa a usar el perfil de otro aparato tuyo (con el código de 8 letras; ver apolus_mover_aparato).
-- Devuelve {ok, error} sin dar error, para que los intentos fallidos se queden apuntados.
create or replace function public.apolus_unir_aparato(codigo text, aparato text default '') returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  yo uuid := (select auth.uid());
  c text := public.apolus_normal(codigo);
  destino uuid;
begin
  if yo is null then raise exception 'Sin sesión'; end if;
  if public.apolus_demasiados(yo, 10) then
    return jsonb_build_object('ok', false, 'error', 'Demasiados intentos. Espera un rato y vuelve a probar.');
  end if;
  select x.perfil into destino from public.apolus_codigos x where x.codigo = c and x.caduca > now();
  if destino is null then
    insert into public.apolus_fallos (usuario) values (yo);
    return jsonb_build_object('ok', false, 'error', 'Ese código no vale o ya ha caducado.');
  end if;
  perform public.apolus_mover_aparato(yo, destino, aparato);
  delete from public.apolus_codigos x where x.codigo = c;
  return jsonb_build_object('ok', true) || public.apolus_yo();
end $$;

-- ---------------------------------------------------------------- tu cuenta (usuario y contraseña)

-- Si un usuario se puede coger: {ok (si tiene buena forma), libre, error?}. Para decirlo mientras lo escribes.
create or replace function public.apolus_libre(usuario text) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  u text := public.apolus_usuario(usuario);
begin
  if (select auth.uid()) is null then raise exception 'Sin sesión'; end if;
  if u !~ '^[a-z0-9._]{3,24}$' then
    return jsonb_build_object('ok', false, 'libre', false, 'error', 'De 3 a 24 letras sin tildes, números, puntos o guiones bajos');
  end if;
  return jsonb_build_object('ok', true, 'libre', not exists (select 1 from public.apolus_cuentas k where k.usuario = u));
end $$;

-- Crea tu cuenta para tu perfil (si este aparato aún no tiene perfil, lo crea con [nombre]). Devuelve tu perfil.
create or replace function public.apolus_crear_cuenta(usuario text, clave text, nombre text default null, aparato text default '')
returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  yo uuid := (select auth.uid());
  pid uuid := public.apolus_mi_perfil();
  u text := public.apolus_usuario(usuario);
begin
  if yo is null then raise exception 'Sin sesión'; end if;
  if u !~ '^[a-z0-9._]{3,24}$' then raise exception 'El usuario: de 3 a 24 letras sin tildes, números, puntos o guiones bajos'; end if;
  if char_length(coalesce(clave, '')) < 8 then raise exception 'La contraseña tiene que tener 8 caracteres o más'; end if;
  if octet_length(clave) > 72 then raise exception 'La contraseña es demasiado larga'; end if;
  if pid is not null and exists (select 1 from public.apolus_cuentas k where k.perfil = pid) then
    raise exception 'Tu perfil ya tiene cuenta';
  end if;
  if exists (select 1 from public.apolus_cuentas k where k.usuario = u) then raise exception 'Ese usuario ya lo tiene otra persona'; end if;
  if pid is null then
    perform public.apolus_crear(nombre, aparato);
    pid := public.apolus_mi_perfil();
  end if;
  insert into public.apolus_cuentas (perfil, usuario, clave) values (pid, u, extensions.crypt(clave, extensions.gen_salt('bf', 10)));
  return public.apolus_yo();
exception when unique_violation then
  raise exception 'Ese usuario ya lo tiene otra persona';
end $$;

-- Entra con tu usuario y tu contraseña: este aparato pasa a tu perfil (ver apolus_mover_aparato).
-- Devuelve {ok, error} sin dar error, para que los intentos fallidos se queden apuntados.
create or replace function public.apolus_entrar(usuario text, clave text, aparato text default '') returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  yo uuid := (select auth.uid());
  u text := public.apolus_usuario(usuario);
  k public.apolus_cuentas;
begin
  if yo is null then raise exception 'Sin sesión'; end if;
  if public.apolus_demasiadas_claves(yo, u) then
    return jsonb_build_object('ok', false, 'error', 'Demasiados intentos. Espera un rato y vuelve a probar.');
  end if;
  select * into k from public.apolus_cuentas x where x.usuario = u;
  if not found or k.clave <> extensions.crypt(coalesce(clave, ''), k.clave) then
    insert into public.apolus_fallos (usuario) values (yo);
    insert into public.apolus_fallos_cuenta (usuario) values (u);
    return jsonb_build_object('ok', false, 'error', 'El usuario o la contraseña no son correctos.');
  end if;
  perform public.apolus_mover_aparato(yo, k.perfil, aparato);
  return jsonb_build_object('ok', true) || public.apolus_yo();
end $$;

-- Cambia tu contraseña (con la de ahora). {ok, error} sin dar error, como al entrar.
create or replace function public.apolus_cambiar_clave(actual text, nueva text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  yo uuid := (select auth.uid());
  k public.apolus_cuentas;
begin
  if yo is null then raise exception 'Sin sesión'; end if;
  select * into k from public.apolus_cuentas x where x.perfil = public.apolus_mi_perfil();
  if not found then return jsonb_build_object('ok', false, 'error', 'Tu perfil no tiene cuenta.'); end if;
  if public.apolus_demasiadas_claves(yo, k.usuario) then
    return jsonb_build_object('ok', false, 'error', 'Demasiados intentos. Espera un rato y vuelve a probar.');
  end if;
  if k.clave <> extensions.crypt(coalesce(actual, ''), k.clave) then
    insert into public.apolus_fallos (usuario) values (yo);
    insert into public.apolus_fallos_cuenta (usuario) values (k.usuario);
    return jsonb_build_object('ok', false, 'error', 'La contraseña de ahora no es esa.');
  end if;
  if char_length(coalesce(nueva, '')) < 8 then
    return jsonb_build_object('ok', false, 'error', 'La contraseña nueva tiene que tener 8 caracteres o más.');
  end if;
  if octet_length(nueva) > 72 then return jsonb_build_object('ok', false, 'error', 'La contraseña nueva es demasiado larga.'); end if;
  update public.apolus_cuentas x set clave = extensions.crypt(nueva, extensions.gen_salt('bf', 10)), cambiada = now()
  where x.perfil = k.perfil;
  return jsonb_build_object('ok', true);
end $$;

-- Este aparato deja el perfil (todo = true: borra el perfil entero, con sus amistades y su cuenta).
-- Si era el último aparato del perfil y no tiene cuenta, el perfil se borra también (con cuenta, te espera).
create or replace function public.apolus_salir(todo boolean default false) returns void
language plpgsql security definer set search_path = '' as $$
declare
  yo uuid := (select auth.uid());
  pid uuid := public.apolus_mi_perfil();
begin
  if pid is null then return; end if;
  if todo then
    delete from public.apolus_perfiles x where x.id = pid;
    return;
  end if;
  delete from public.apolus_aparatos a where a.usuario = yo;
  if not exists (select 1 from public.apolus_aparatos a where a.perfil = pid)
     and not exists (select 1 from public.apolus_cuentas k where k.perfil = pid) then
    delete from public.apolus_perfiles x where x.id = pid;
  end if;
end $$;

-- ---------------------------------------------------------------- lo que escuchas

-- Lo que suena ahora. Si otro aparato tuyo está sonando, una pausa de este no lo tapa.
create or replace function public.apolus_sonando(datos jsonb) returns void
language plpgsql security definer set search_path = '' as $$
declare
  yo uuid := (select auth.uid());
  p public.apolus_perfiles;
begin
  select * into p from public.apolus_perfiles x where x.id = public.apolus_mi_perfil();
  if not found then return; end if;
  if datos is not null and (jsonb_typeof(datos) <> 'object' or length(datos::text) > 2000) then
    raise exception 'Lo que suena no tiene buena forma';
  end if;
  if not p.compartir then
    update public.apolus_perfiles x set sonando = null, visto = now() where x.id = p.id;
    return;
  end if;
  if p.sonando_de is not null and p.sonando_de <> yo and public.apolus_vivo(p.sonando) and not public.apolus_vivo(datos) then
    update public.apolus_perfiles x set visto = now() where x.id = p.id;
    return;
  end if;
  update public.apolus_perfiles x set sonando = datos, sonando_de = yo, sonando_en = now(), visto = now() where x.id = p.id;
end $$;

-- Tu resumen (lo que más escuchas). Sin compartir no se guarda.
-- Lo que escuchas es tuyo: tus horas y cuántas veces pones cada cosa no salen de tu aparato. Por si las manda una
-- versión de antes, el servidor las quita también (min, distintas, ms y v, estén donde estén) de tu resumen y tu estante.
create or replace function public.apolus_sin_cifras(d jsonb) returns jsonb
language plpgsql immutable set search_path = '' as $$
begin
  if jsonb_typeof(d) = 'object' then
    return (select coalesce(jsonb_object_agg(e.k, public.apolus_sin_cifras(e.v)), '{}'::jsonb)
            from jsonb_each(d) as e(k, v) where e.k not in ('min', 'distintas', 'ms', 'v'));
  elsif jsonb_typeof(d) = 'array' then
    return (select coalesce(jsonb_agg(public.apolus_sin_cifras(e.v) order by e.i), '[]'::jsonb)
            from jsonb_array_elements(d) with ordinality as e(v, i));
  end if;
  return d;
end $$;

create or replace function public.apolus_resumen(datos jsonb) returns void
language plpgsql security definer set search_path = '' as $$
declare
  pid uuid := public.apolus_mi_perfil();
begin
  if pid is null then return; end if;
  if datos is not null and (jsonb_typeof(datos) <> 'object' or length(datos::text) > 16000) then
    raise exception 'El resumen no tiene buena forma';
  end if;
  update public.apolus_perfiles x set
    resumen = case when x.compartir then public.apolus_sin_cifras(datos) end,
    resumen_en = now(),
    visto = now()
  where x.id = pid;
end $$;

-- ---------------------------------------------------------------- amigos

-- Pide amistad con el código de 6 letras de alguien. Si esa persona ya te la había pedido, ya sois amigos.
-- Devuelve {ok, error?, estado: 'pedida' | 'amigos', nombre?} sin dar error (los fallos se quedan apuntados).
create or replace function public.apolus_pedir(codigo text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  yo uuid := (select auth.uid());
  pid uuid := public.apolus_mi_perfil();
  c text := public.apolus_normal(codigo);
  otro public.apolus_perfiles;
  m public.apolus_amistades;
begin
  if yo is null then raise exception 'Sin sesión'; end if;
  if pid is null then return jsonb_build_object('ok', false, 'error', 'Primero crea tu perfil.'); end if;
  if public.apolus_demasiados(yo, 20) then
    return jsonb_build_object('ok', false, 'error', 'Demasiados intentos. Espera un rato y vuelve a probar.');
  end if;
  select * into otro from public.apolus_perfiles x where x.codigo = c;
  if not found then
    insert into public.apolus_fallos (usuario) values (yo);
    return jsonb_build_object('ok', false, 'error', 'No hay nadie con ese código.');
  end if;
  if otro.id = pid then return jsonb_build_object('ok', false, 'error', 'Ese es tu propio código.'); end if;
  select * into m from public.apolus_amistades x where (x.de = pid and x.para = otro.id) or (x.de = otro.id and x.para = pid);
  if found then
    if m.aceptada then return jsonb_build_object('ok', true, 'estado', 'amigos', 'nombre', otro.nombre); end if;
    if m.de = otro.id then
      update public.apolus_amistades x set aceptada = true, aceptada_en = now() where x.de = otro.id and x.para = pid;
      return jsonb_build_object('ok', true, 'estado', 'amigos', 'nombre', otro.nombre);
    end if;
    return jsonb_build_object('ok', true, 'estado', 'pedida', 'nombre', otro.nombre);
  end if;
  if (select count(*) from public.apolus_amistades x where x.de = pid and not x.aceptada) >= 50 then
    return jsonb_build_object('ok', false, 'error', 'Tienes demasiadas solicitudes sin responder.');
  end if;
  insert into public.apolus_amistades (de, para) values (pid, otro.id);
  return jsonb_build_object('ok', true, 'estado', 'pedida', 'nombre', otro.nombre);
end $$;

-- Acepta (o rechaza) la solicitud que te ha mandado [otro].
create or replace function public.apolus_responder(otro uuid, aceptar boolean) returns void
language plpgsql security definer set search_path = '' as $$
declare
  pid uuid := public.apolus_mi_perfil();
begin
  if pid is null then raise exception 'Este aparato no tiene perfil'; end if;
  if aceptar then
    update public.apolus_amistades x set aceptada = true, aceptada_en = coalesce(x.aceptada_en, now())
    where x.de = otro and x.para = pid;
  else
    delete from public.apolus_amistades x where x.de = otro and x.para = pid and not x.aceptada;
  end if;
end $$;

-- Deja de ser amigo de [otro] (o retira la solicitud que le mandaste).
create or replace function public.apolus_quitar(otro uuid) returns void
language plpgsql security definer set search_path = '' as $$
declare
  pid uuid := public.apolus_mi_perfil();
begin
  if pid is null then raise exception 'Este aparato no tiene perfil'; end if;
  delete from public.apolus_amistades x where (x.de = pid and x.para = otro) or (x.de = otro and x.para = pid);
end $$;

-- Tus amigos con lo que escuchan, las solicitudes que te han mandado y las que has mandado tú.
-- fondo: lo pide Apolus solo (para avisarte de solicitudes), sin que lo estés mirando: no cuenta como «activo».
drop function if exists public.apolus_amigos();
create or replace function public.apolus_amigos(fondo boolean default false) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  pid uuid := public.apolus_mi_perfil();
  r jsonb;
begin
  if pid is null then raise exception 'Este aparato no tiene perfil'; end if;
  if not coalesce(fondo, false) then
    update public.apolus_perfiles x set visto = now() where x.id = pid;
  end if;
  select jsonb_build_object(
    'ahora', floor(extract(epoch from now()) * 1000),
    'amigos', coalesce(jsonb_agg(
        jsonb_build_object('id', p.id, 'nombre', p.nombre, 'color', p.color, 'compartir', p.compartir, 'foto', p.foto,
                           'banner', p.banner, 'visto', floor(extract(epoch from p.visto) * 1000))
        || case when p.compartir then jsonb_build_object(
             'sonando', p.sonando,
             'sonando_en', floor(extract(epoch from p.sonando_en) * 1000),
             'resumen', p.resumen)
           else '{}'::jsonb end
        order by p.nombre) filter (where m.aceptada), '[]'::jsonb),
    'pedidas', coalesce(jsonb_agg(jsonb_build_object('id', p.id, 'nombre', p.nombre, 'color', p.color, 'foto', p.foto,
        'creada', floor(extract(epoch from m.creada) * 1000)) order by m.creada desc)
        filter (where not m.aceptada and m.para = pid), '[]'::jsonb),
    'enviadas', coalesce(jsonb_agg(jsonb_build_object('id', p.id, 'nombre', p.nombre, 'color', p.color,
        'creada', floor(extract(epoch from m.creada) * 1000)) order by m.creada desc)
        filter (where not m.aceptada and m.de = pid), '[]'::jsonb)
  ) into r
  from public.apolus_amistades m
  join public.apolus_perfiles p on p.id = case when m.de = pid then m.para else m.de end
  where m.de = pid or m.para = pid;
  return r;
end $$;

-- ---------------------------------------------------------------- tu foto y tu banner

-- Pone tu foto (un JPEG en base64) o la quita (con null o ''). Devuelve tu perfil, como apolus_yo.
create or replace function public.apolus_poner_foto(datos text default null) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  pid uuid := public.apolus_mi_perfil();
  d text := apolus_poner_foto.datos;
begin
  if pid is null then raise exception 'Este aparato no tiene perfil'; end if;
  if coalesce(d, '') = '' then
    delete from public.apolus_fotos x where x.perfil = pid;
    update public.apolus_perfiles x set foto = null where x.id = pid;
  else
    if char_length(d) > 120000 or d !~ '^/9j/[A-Za-z0-9+/]+={0,2}$' then
      raise exception 'La foto no tiene buena forma';
    end if;
    insert into public.apolus_fotos as x (perfil, datos, cambiada) values (pid, d, now())
      on conflict (perfil) do update set datos = excluded.datos, cambiada = excluded.cambiada;
    update public.apolus_perfiles x set foto = (extract(epoch from clock_timestamp()) * 1000)::bigint where x.id = pid;
  end if;
  return public.apolus_yo();
end $$;

-- La foto de alguien ({datos, v}): la tuya, la de un amigo o la de quien te ha pedido amistad
-- (para que sepas quién es). A quien tú se la has pedido no le ves la suya hasta que acepte.
-- Null si no tiene o no puedes verla.
create or replace function public.apolus_foto(otro uuid) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  pid uuid := public.apolus_mi_perfil();
  r jsonb;
begin
  if pid is null then raise exception 'Este aparato no tiene perfil'; end if;
  if otro <> pid and not exists (
    select 1 from public.apolus_amistades m
    where (m.de = otro and m.para = pid) or (m.aceptada and m.de = pid and m.para = otro)
  ) then return null; end if;
  select jsonb_build_object('datos', f.datos, 'v', p.foto) into r
  from public.apolus_perfiles p join public.apolus_fotos f on f.perfil = p.id
  where p.id = otro;
  return r;
end $$;

-- Pone tu banner (un JPEG ancho en base64) o lo quita (con null o ''). Devuelve tu perfil, como apolus_yo.
create or replace function public.apolus_poner_banner(datos text default null) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  pid uuid := public.apolus_mi_perfil();
  d text := apolus_poner_banner.datos;
begin
  if pid is null then raise exception 'Este aparato no tiene perfil'; end if;
  if coalesce(d, '') = '' then
    delete from public.apolus_banners x where x.perfil = pid;
    update public.apolus_perfiles x set banner = null where x.id = pid;
  else
    if char_length(d) > 400000 or d !~ '^/9j/[A-Za-z0-9+/]+={0,2}$' then
      raise exception 'El banner no tiene buena forma';
    end if;
    insert into public.apolus_banners as x (perfil, datos, cambiado) values (pid, d, now())
      on conflict (perfil) do update set datos = excluded.datos, cambiado = excluded.cambiado;
    update public.apolus_perfiles x set banner = (extract(epoch from clock_timestamp()) * 1000)::bigint where x.id = pid;
  end if;
  return public.apolus_yo();
end $$;

-- El banner de alguien ({datos, v}): el tuyo o el de un amigo. Null si no tiene o no puedes verlo.
create or replace function public.apolus_banner(otro uuid) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  pid uuid := public.apolus_mi_perfil();
  r jsonb;
begin
  if pid is null then raise exception 'Este aparato no tiene perfil'; end if;
  if otro <> pid and not exists (
    select 1 from public.apolus_amistades m
    where m.aceptada and ((m.de = pid and m.para = otro) or (m.de = otro and m.para = pid))
  ) then return null; end if;
  select jsonb_build_object('datos', b.datos, 'v', p.banner) into r
  from public.apolus_perfiles p join public.apolus_banners b on b.perfil = p.id
  where p.id = otro;
  return r;
end $$;

-- ---------------------------------------------------------------- tu estante y el perfil de un amigo

-- Publica tu estante (ver la tabla). Sin compartir (o con null) se borra.
create or replace function public.apolus_estante(datos jsonb) returns void
language plpgsql security definer set search_path = '' as $$
declare
  p public.apolus_perfiles;
begin
  select * into p from public.apolus_perfiles x where x.id = public.apolus_mi_perfil();
  if not found then return; end if;
  if datos is not null and (jsonb_typeof(datos) <> 'object' or length(datos::text) > 500000) then
    raise exception 'El estante no tiene buena forma';
  end if;
  if datos is null or not p.compartir then
    delete from public.apolus_estantes x where x.perfil = p.id;
    return;
  end if;
  insert into public.apolus_estantes as x (perfil, datos, cambiado) values (p.id, public.apolus_sin_cifras(datos), now())
    on conflict (perfil) do update set datos = excluded.datos, cambiado = excluded.cambiado;
end $$;

-- El perfil de alguien: el tuyo o el de un amigo (si no, null). Su nombre, su color, su foto, cuándo
-- estuvo activo y desde cuándo sois amigos; si comparte, también lo que suena, su resumen y su estante.
create or replace function public.apolus_perfil(otro uuid) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  pid uuid := public.apolus_mi_perfil();
  desde timestamptz;
  p public.apolus_perfiles;
  e public.apolus_estantes;
begin
  if pid is null then raise exception 'Este aparato no tiene perfil'; end if;
  if otro <> pid then
    select coalesce(m.aceptada_en, m.creada) into desde from public.apolus_amistades m
    where m.aceptada and ((m.de = pid and m.para = otro) or (m.de = otro and m.para = pid));
    if not found then return null; end if;
  end if;
  select * into p from public.apolus_perfiles x where x.id = otro;
  if not found then return null; end if;
  select * into e from public.apolus_estantes x where x.perfil = otro;
  return jsonb_build_object(
    'ahora', floor(extract(epoch from now()) * 1000),
    'id', p.id, 'nombre', p.nombre, 'color', p.color, 'compartir', p.compartir, 'foto', p.foto, 'banner', p.banner,
    'visto', floor(extract(epoch from p.visto) * 1000),
    'desde', floor(extract(epoch from desde) * 1000)
  ) || case when p.compartir then jsonb_build_object(
    'sonando', p.sonando,
    'sonando_en', floor(extract(epoch from p.sonando_en) * 1000),
    'resumen', p.resumen,
    'estante', e.datos,
    'estante_en', floor(extract(epoch from e.cambiado) * 1000))
  else '{}'::jsonb end;
end $$;

-- ---------------------------------------------------------------- tus gustos

-- Tus gustos: lo que traes de tu Wrapped o tu Recap (artistas, canciones, ondas) y lo que pones a mano. Uno por
-- perfil, igual en todos tus aparatos. [cambiado]: cuándo los cambió el aparato que los mandó (ms): gana el más nuevo.
create table if not exists public.apolus_gustos (
  perfil uuid primary key references public.apolus_perfiles (id) on delete cascade,
  datos jsonb not null,
  cambiado bigint not null default 0
);

-- Tus gustos ({datos, cambiado}), o null si aún no hay.
create or replace function public.apolus_gustos() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
  pid uuid := public.apolus_mi_perfil();
  r jsonb;
begin
  if pid is null then raise exception 'Este aparato no tiene perfil'; end if;
  select jsonb_build_object('datos', g.datos, 'cambiado', g.cambiado) into r from public.apolus_gustos g where g.perfil = pid;
  return r;
end $$;

-- Guarda tus gustos si son más nuevos ([cuando], ms) que los que hay, y devuelve los que quedan ({datos, cambiado}):
-- si otro aparato tuyo los cambió después, vuelven esos.
create or replace function public.apolus_poner_gustos(datos jsonb, cuando bigint) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  pid uuid := public.apolus_mi_perfil();
begin
  if pid is null then raise exception 'Este aparato no tiene perfil'; end if;
  if datos is null or jsonb_typeof(datos) <> 'object' or length(datos::text) > 200000 then
    raise exception 'Los gustos no tienen buena forma';
  end if;
  insert into public.apolus_gustos as g (perfil, datos, cambiado) values (pid, datos, coalesce(cuando, 0))
    on conflict (perfil) do update set datos = excluded.datos, cambiado = excluded.cambiado
    where g.cambiado < excluded.cambiado;
  return public.apolus_gustos();
end $$;

-- ---------------------------------------------------------------- permisos

revoke execute on function public.apolus_mi_perfil() from public, anon, authenticated;
revoke execute on function public.apolus_gustos() from public, anon;
revoke execute on function public.apolus_poner_gustos(jsonb, bigint) from public, anon;
revoke execute on function public.apolus_letras(int) from public, anon, authenticated;
revoke execute on function public.apolus_normal(text) from public, anon, authenticated;
revoke execute on function public.apolus_vivo(jsonb) from public, anon, authenticated;
revoke execute on function public.apolus_demasiados(uuid, int) from public, anon, authenticated;
revoke execute on function public.apolus_usuario(text) from public, anon, authenticated;
revoke execute on function public.apolus_demasiadas_claves(uuid, text) from public, anon, authenticated;
revoke execute on function public.apolus_mover_aparato(uuid, uuid, text) from public, anon, authenticated;
revoke execute on function public.apolus_sin_cifras(jsonb) from public, anon, authenticated;
revoke execute on function public.apolus_poner_banner(text) from public, anon;
revoke execute on function public.apolus_banner(uuid) from public, anon;
revoke execute on function public.apolus_libre(text) from public, anon;
revoke execute on function public.apolus_crear_cuenta(text, text, text, text) from public, anon;
revoke execute on function public.apolus_entrar(text, text, text) from public, anon;
revoke execute on function public.apolus_cambiar_clave(text, text) from public, anon;
revoke execute on function public.apolus_yo() from public, anon;
revoke execute on function public.apolus_crear(text, text) from public, anon;
revoke execute on function public.apolus_cambiar(text, boolean, int) from public, anon;
revoke execute on function public.apolus_codigo_aparato() from public, anon;
revoke execute on function public.apolus_ver_codigo(text) from public, anon;
revoke execute on function public.apolus_unir_aparato(text, text) from public, anon;
revoke execute on function public.apolus_salir(boolean) from public, anon;
revoke execute on function public.apolus_sonando(jsonb) from public, anon;
revoke execute on function public.apolus_resumen(jsonb) from public, anon;
revoke execute on function public.apolus_pedir(text) from public, anon;
revoke execute on function public.apolus_responder(uuid, boolean) from public, anon;
revoke execute on function public.apolus_quitar(uuid) from public, anon;
revoke execute on function public.apolus_amigos(boolean) from public, anon;
revoke execute on function public.apolus_poner_foto(text) from public, anon;
revoke execute on function public.apolus_foto(uuid) from public, anon;
revoke execute on function public.apolus_estante(jsonb) from public, anon;
revoke execute on function public.apolus_perfil(uuid) from public, anon;
grant execute on function public.apolus_yo() to authenticated;
grant execute on function public.apolus_crear(text, text) to authenticated;
grant execute on function public.apolus_cambiar(text, boolean, int) to authenticated;
grant execute on function public.apolus_codigo_aparato() to authenticated;
grant execute on function public.apolus_ver_codigo(text) to authenticated;
grant execute on function public.apolus_unir_aparato(text, text) to authenticated;
grant execute on function public.apolus_salir(boolean) to authenticated;
grant execute on function public.apolus_sonando(jsonb) to authenticated;
grant execute on function public.apolus_resumen(jsonb) to authenticated;
grant execute on function public.apolus_pedir(text) to authenticated;
grant execute on function public.apolus_responder(uuid, boolean) to authenticated;
grant execute on function public.apolus_quitar(uuid) to authenticated;
grant execute on function public.apolus_amigos(boolean) to authenticated;
grant execute on function public.apolus_poner_foto(text) to authenticated;
grant execute on function public.apolus_foto(uuid) to authenticated;
grant execute on function public.apolus_poner_banner(text) to authenticated;
grant execute on function public.apolus_banner(uuid) to authenticated;
grant execute on function public.apolus_estante(jsonb) to authenticated;
grant execute on function public.apolus_perfil(uuid) to authenticated;
grant execute on function public.apolus_libre(text) to authenticated;
grant execute on function public.apolus_crear_cuenta(text, text, text, text) to authenticated;
grant execute on function public.apolus_entrar(text, text, text) to authenticated;
grant execute on function public.apolus_cambiar_clave(text, text) to authenticated;
grant execute on function public.apolus_gustos() to authenticated;
grant execute on function public.apolus_poner_gustos(jsonb, bigint) to authenticated;

-- Las tablas, cerradas: todo pasa por las funciones de arriba.
alter table public.apolus_perfiles enable row level security;
alter table public.apolus_aparatos enable row level security;
alter table public.apolus_amistades enable row level security;
alter table public.apolus_codigos enable row level security;
alter table public.apolus_fallos enable row level security;
alter table public.apolus_fotos enable row level security;
alter table public.apolus_banners enable row level security;
alter table public.apolus_estantes enable row level security;
alter table public.apolus_cuentas enable row level security;
alter table public.apolus_fallos_cuenta enable row level security;
alter table public.apolus_gustos enable row level security;
revoke all on public.apolus_perfiles from anon, authenticated;
revoke all on public.apolus_aparatos from anon, authenticated;
revoke all on public.apolus_amistades from anon, authenticated;
revoke all on public.apolus_codigos from anon, authenticated;
revoke all on public.apolus_fallos from anon, authenticated;
revoke all on public.apolus_fotos from anon, authenticated;
revoke all on public.apolus_banners from anon, authenticated;
revoke all on public.apolus_estantes from anon, authenticated;
revoke all on public.apolus_cuentas from anon, authenticated;
revoke all on public.apolus_fallos_cuenta from anon, authenticated;
revoke all on public.apolus_gustos from anon, authenticated;

-- Lo que ya estaba publicado, sin cifras (0.25: tus horas son solo tuyas).
update public.apolus_perfiles x set resumen = public.apolus_sin_cifras(x.resumen) where x.resumen is not null;
update public.apolus_estantes x set datos = public.apolus_sin_cifras(x.datos);

-- Limpieza: los fallos de hace más de un día y los códigos caducados (se llama sola al pedir códigos).
delete from public.apolus_fallos where en < now() - interval '1 day';
delete from public.apolus_fallos_cuenta where en < now() - interval '1 day';
delete from public.apolus_codigos where caduca < now();

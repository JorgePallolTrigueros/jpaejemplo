'use strict';

const $ = s => document.querySelector(s);
const demo = globalThis.LIBRERIA_DEMO;
const cesta = new Map();
const dialogo = $('dialog');
const euros = n => new Intl.NumberFormat('es-ES',{style:'currency',currency:'EUR'}).format(n);
const plano = s => s.toLowerCase().normalize('NFD').replace(/\p{M}/gu,'');
let libros = [], tema = '', sesion = {}, reloj;

function el(tag,texto='',clase='') {
  const n = document.createElement(tag);
  n.textContent = texto;
  if (clase) n.className = clase;
  return n;
}
function grupo(clase,...nodos) {
  const n = el('div','',clase);
  n.append(...nodos);
  return n;
}
function boton(texto,accion,clase) {
  const b = el('button',texto,clase);
  b.type = 'button';
  b.onclick = () => ejecutar(b,accion);
  return b;
}
async function ejecutar(b,accion) {
  if (b.disabled) return;
  b.disabled = true;
  $('#error').textContent = '';
  try { await accion(); }
  catch(e) {
    const mensaje = e instanceof TypeError ? 'No se pudo completar la operación.' : e.message;
    if (dialogo.open) $('#error').textContent = mensaje;
    else aviso(mensaje);
  } finally { b.disabled = false; }
}
function aviso(texto) {
  clearTimeout(reloj);
  $('#aviso').textContent = texto;
  reloj = setTimeout(()=>$('#aviso').textContent='',2900);
}
function abrir(titulo,...nodos) {
  $('#error').textContent = '';
  $('#nombre').textContent = titulo;
  $('#detalle').replaceChildren(...nodos);
  if (!dialogo.open) dialogo.showModal();
  dialogo.scrollTop = 0;
  $('#cerrar').focus({preventScroll:true});
}
$('#cerrar').onclick = () => dialogo.close();

async function api(ruta,metodo='GET',body) {
  if (demo) throw new Error('La demo funciona sin servidor.');
  const headers = {Accept:'application/json'};
  if (metodo !== 'GET') {
    headers['X-CSRF-TOKEN'] = sesion.csrf;
    if (body && !(body instanceof URLSearchParams)) {
      headers['Content-Type'] = 'application/json';
      body = JSON.stringify(body);
    }
  }
  const resp = await fetch(ruta,{method:metodo,body,headers,cache:'no-store',credentials:'same-origin',redirect:'error'});
  if (!resp.ok) {
    if (resp.status === 401 && ruta === '/api/login') throw new Error('Usuario o contraseña incorrectos.');
    if (ruta !== '/api/sesion' && (resp.status === 401 || resp.status === 403)) {
      await identidad();
      throw new Error('Comprueba tu sesión y vuelve a intentarlo.');
    }
    if (resp.status === 409) throw new Error(ruta === '/api/registro' ? 'Elige otro nombre de usuario.' :
      'Ha cambiado el catálogo. Vuelve a cargar la página para revisar los importes.');
    throw new Error('Revisa los datos e inténtalo de nuevo.');
  }
  return resp.status === 204 || resp.status === 201 && ruta === '/api/registro' ? null : resp.json();
}
async function identidad() {
  sesion = await api('/api/sesion');
  $('#cuenta').hidden = false;
  $('#cuenta').textContent = sesion.usuario || 'Entrar';
}
function portada(libro) {
  const n = el('div','','libro');
  const img = el('img');
  img.alt = '';
  img.src = 'arte/' + ((libro.isbn % 10) % 8) + '.svg';
  n.append(img,el('b',libro.titulo),el('small',libro.autor));
  return n;
}
function catalogo() {
  const q = plano($('#busca').value.trim());
  const lista = libros.filter(l=>(!tema || l.tema === tema) && plano(l.titulo+' '+l.autor).includes(q));
  $('nav').replaceChildren(...['',...new Set(libros.map(l=>l.tema))].map(t=>{
    const b = boton(t || 'Todos',()=>{tema=t;catalogo();});
    b.setAttribute('aria-pressed',String(t===tema));
    return b;
  }));
  $('#recuento').textContent = lista.length === 1 ? '1 libro' : lista.length+' libros';
  $('#catalogo').replaceChildren(...lista.map(l=>{
    const ficha = boton('',()=>ver(l),'ficha');
    ficha.setAttribute('aria-label','Ver '+l.titulo);
    ficha.append(grupo('papel',portada(l)),el('strong',l.titulo),el('span',l.autor));
    return grupo('item',ficha,grupo('barra',el('b',euros(l.precio)),boton('＋ Añadir',()=>cambiar(l,1),'sumar')));
  }));
  if (!lista.length) $('#catalogo').append(el('p','No hay libros con estos filtros.'));
}
function ver(l) {
  abrir(l.titulo,grupo('papel',portada(l)),el('p',l.autor+' · '+l.tema+' · '+l.paginas+' páginas'),
    el('p','ISBN '+l.isbn),boton('Añadir a la cesta · '+euros(l.precio),()=>{cambiar(l,1);bolsa();},'tinta'),
    ...(sesion.admin?[boton('Editar libro',()=>editar(l))]:[]));
}
function cambiar(l,paso) {
  const cantidad = (cesta.get(l.isbn)||0)+paso;
  if (cantidad>25 || (cesta.size>=60 && !cesta.has(l.isbn))) throw new Error('Máximo de 25 unidades por título y 60 títulos.');
  if (cantidad<=0) cesta.delete(l.isbn);
  else cesta.set(l.isbn,cantidad);
  contador();
  if (!dialogo.open) aviso('Añadido · '+l.titulo);
}
function contador() {
  $('#bolsa').textContent = 'Cesta ('+[...cesta.values()].reduce((a,b)=>a+b,0)+')';
}
function bolsa() {
  if (!cesta.size) return abrir('Tu cesta',el('p','La cesta está vacía.'),boton('Ver libros',()=>dialogo.close(),'tinta'));
  let centimos = 0;
  const lineas = [];
  const filas = [...cesta].map(([isbn,cantidad])=>{
    const l = libros.find(l=>l.isbn===isbn);
    const precio = l.precio;
    centimos += Math.round(precio*100)*cantidad;
    lineas.push({isbn,cantidad,precio});
    const ajuste = delta => { cambiar(l,delta); bolsa(); };
    const menos = boton('−',()=>ajuste(-1));
    const mas = boton('+',()=>ajuste(1));
    menos.setAttribute('aria-label','Restar '+l.titulo);
    mas.setAttribute('aria-label','Sumar '+l.titulo);
    return grupo('barra linea',el('strong',l.titulo),grupo('cantidad',menos,el('span',cantidad),mas),el('b',euros(precio*cantidad)));
  });
  const completar = async()=>{
    if (!demo && !sesion.usuario) return acceso(false,true);
    const recibo = demo ? {total:centimos/100} : await api('/api/pedidos','POST',{lineas});
    cesta.clear();
    contador();
    abrir(demo?'Pedido simulado':'Pedido registrado',el('p',(demo?'Total de ejemplo':'Pedido '+recibo.pedido)+' · '+euros(recibo.total)),
      el('p','No se ha realizado ningún cobro.'),boton('Volver a los libros',()=>dialogo.close(),'tinta'));
  };
  abrir('Tu cesta',...filas,grupo('barra',el('strong','Total'),el('strong',euros(centimos/100))),
    el('p',demo?'Simulación local, sin datos personales ni pagos.':'La librería registra el pedido. No procesa pagos.'),
    boton(demo?'Simular pedido':sesion.usuario?'Confirmar pedido':'Entrar para continuar',completar,'tinta'),
    boton('Vaciar',()=>{cesta.clear();contador();bolsa();}));
}

function campo(texto,name,valor='',maxLength=80,tipo='text',extra={}) {
  const label = el('label',texto);
  const control = el('input');
  Object.assign(control,{type:tipo,name,value:valor,required:true,maxLength,...extra});
  label.append(control);
  return label;
}
function formulario(texto,accion,...campos) {
  const form = el('form');
  form.method = 'post';
  const enviar = el('button',texto,'tinta');
  enviar.type = 'submit';
  form.append(...campos,enviar);
  form.onsubmit = e=>{e.preventDefault();ejecutar(enviar,()=>accion(Object.fromEntries(new FormData(form))));};
  return form;
}
function acceso(alta=false,pedido=false) {
  const f = formulario(alta?'Crear cuenta':'Entrar',async v=>{
    if (alta) await api('/api/registro','POST',v);
    await api('/api/login','POST',new URLSearchParams({username:v.usuario,password:v.clave}));
    await identidad();
    if (pedido) bolsa(); else dialogo.close();
  },campo('Usuario','usuario','',40,'text',{pattern:'[A-Za-z0-9._\\-]{3,40}',autocomplete:'username'}),
    ...(alta?[campo('Nombre','nombre'),campo('Apellidos','apellidos','',120),campo('Dirección de entrega','direccion','',220)]:[]),
    campo('Contraseña (mínimo 12 caracteres)','clave','',128,'password',{minLength:12,autocomplete:alta?'new-password':'current-password'}));
  abrir(alta?'Crear cuenta':'Acceso',el('p','Para probar el proyecto utiliza datos ficticios.'),f,
    boton(alta?'Ya tengo cuenta':'Crear cuenta',()=>acceso(!alta,pedido)));
}
function editar(l) {
  const temas = el('label','Tema');
  const select = el('select');
  select.name = 'temaId';
  for(const [id,t] of new Map(libros.map(v=>[v.temaId,v.tema]))) select.add(new Option(t,id));
  select.value = l.temaId;
  temas.append(select);
  abrir('Editar libro',formulario('Guardar',async v=>{
    for(const k of ['paginas','precio','temaId']) v[k]=Number(v[k]);
    Object.assign(l,await api('/api/libros/'+l.isbn,'PUT',v));
    catalogo();
    dialogo.close();
  },campo('Título','titulo',l.titulo,140),campo('Autor','autor',l.autor,120),temas,
    campo('Páginas','paginas',l.paginas,6,'number',{min:1,max:50000}),
    campo('Precio','precio',l.precio,12,'number',{step:0.01,min:0,max:99999999.99})));
}
$('#cuenta').onclick = ()=>sesion.usuario ? abrir(sesion.usuario,boton('Cerrar sesión',async()=>{
  await api('/api/logout','POST');
  location.reload();
},'tinta')):acceso();
$('#bolsa').onclick = bolsa;
$('#busca').oninput = catalogo;
async function iniciar(){
  if(!demo) await identidad();
  libros = demo || await api('/GestionLibros');
  $('#volver').hidden = !demo;
  $('#nota').textContent = demo?'Demo local · Cesta temporal':'Proyecto de aprendizaje · Sin pagos';
  catalogo();
}
iniciar().catch(()=>$('#recuento').textContent='Error al cargar los libros. Vuelve a cargar la página.');

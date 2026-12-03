"use strict";
let csrf = "", challenge = "", timer = null, active = false;
let mapLocation = null;
const $ = (id) => document.getElementById(id);
const labels = {pending:"Pendente",received:"Recebido pelo Android",executed:"Execução confirmada",expired:"Expirado",failed:"Falha de execução"};
const commands = {BLOQUEAR:"Bloquear tela",LOCALIZAR:"Solicitar localização",STATUS:"Solicitar status",ROUBADO:"Ativar ROUBADO",SOS:"Ativar SOS",ESCANDALO:"Ativar ESCÂNDALO",SILENCIO:"Silenciar alarme",PARAR:"Encerrar protocolo"};
const date = (stamp) => stamp == null ? "—" : new Date(stamp * 1000).toLocaleString("pt-BR");
function notice(message, error=false) { $("notice").textContent=message; $("notice").classList.toggle("error",error); }
async function api(path, body) {
  const options={credentials:"same-origin",headers:{}};
  if(body !== undefined){options.method="POST";options.headers["Content-Type"]="application/json";options.headers["X-CSRF-Token"]=csrf;options.body=JSON.stringify(body);}
  const response=await fetch(path,options);
  const result=await response.json();
  if(!response.ok){if(response.status===401 && !path.includes("login") && !path.includes("recover")) showLogin();throw new Error(result.error || "Falha na solicitação.");}
  return result;
}
function showLogin(){active=false;clearInterval(timer);timer=null;csrf="";challenge="";mapLocation=null;$("map-container").replaceChildren();$("dashboard").hidden=true;$("logout").hidden=true;$("login-area").hidden=false;$("master-confirm").hidden=true;}
async function showDashboard(){active=true;$("login-area").hidden=true;$("dashboard").hidden=false;$("logout").hidden=false;await refresh();clearInterval(timer);timer=setInterval(()=>{if(!document.hidden && active) refresh().catch(error=>notice(error.message,true));},10000);}
function element(tag,text){const node=document.createElement(tag);node.textContent=text;return node;}
async function refresh(){
  const data=await api("/api/status");
  const telemetry=data.telemetry;
  $("state").textContent=telemetry ? telemetry.state.replaceAll("_"," ") : "Sem comunicação";
  const age=data.last_seen == null ? null : Math.max(0,data.server_time-data.last_seen);
  $("connection").textContent=age===null ? "Android ainda não conectado" : `${age>60?"Comunicação antiga":"Comunicação recente"} · ${telemetry.connectivity}`;
  $("battery").textContent=telemetry ? `${telemetry.battery}%` : "—";
  $("last-seen").textContent=`Última comunicação: ${date(data.last_seen)}`;
  const loc=telemetry?.location;
  mapLocation=loc || null;$("load-map").disabled=!loc;
  if(!loc) $("map-container").replaceChildren();
  $("map").hidden=!loc;
  if(loc){const old=data.server_time-loc.timestamp>120;$("accuracy").textContent=`± ${Math.round(loc.accuracy)} m`;$("location-time").textContent=`${old?"Leitura antiga":"Última leitura"}: ${date(loc.timestamp)}`;$("map").href=`https://www.google.com/maps?q=${loc.latitude},${loc.longitude}`;}
  else{$("accuracy").textContent="Indisponível";$("location-time").textContent="Nenhuma leitura enviada";$("map").removeAttribute("href");}
  $("command-list").replaceChildren();
  for(const command of data.commands){const row=document.createElement("tr");for(const text of [command.command,labels[command.status]||command.status,date(command.created_at),command.detail || (command.status==="pending"?"Aguardando Android":"—")])row.append(element("td",text));$("command-list").append(row);}
  if(!data.commands.length){const row=document.createElement("tr"),cell=element("td","Nenhum comando enviado.");cell.colSpan=4;row.append(cell);$("command-list").append(row);}
  $("events").replaceChildren();
  for(const event of data.events.slice(0,60)){const item=element("li",event.kind + (event.detail ? ` · ${event.detail}` : ""));item.append(element("small",date(event.timestamp)));$("events").append(item);}
  if(!data.events.length)$("events").append(element("li","Nenhum evento registrado."));
  $("contacts").replaceChildren();
  for(const contact of data.contacts){const item=document.createElement("li");item.append(element("span",`${contact.name} · ${contact.phone} · ${contact.permissions.join(", ")}`));const remove=element("button","Revogar cadastro");remove.type="button";remove.addEventListener("click",async()=>{if(!confirm(`Remover ${contact.name} do cadastro do painel? Revogue também no Android.`))return;try{await api("/api/contacts/delete",{id:contact.id});await refresh();notice("Cadastro removido. Revogue também no aplicativo Android.");}catch(error){notice(error.message,true);}});item.append(remove);$("contacts").append(item);}
  $("codes-left").textContent=`Códigos de recuperação restantes: ${data.recovery_codes_remaining}.`;
}
function handle(formId,callback){$(formId).addEventListener("submit",async(event)=>{event.preventDefault();const form=event.currentTarget,button=form.querySelector("button");button.disabled=true;try{await callback(new FormData(form),form);}catch(error){notice(error.message,true);}finally{button.disabled=false;}});}
handle("login-form",async(data,form)=>{const result=await api("/api/login",Object.fromEntries(data));csrf=result.csrf;form.reset();await showDashboard();notice("Sessão autenticada. Comandos aguardam confirmação do aparelho.");});
handle("recover-form",async(data,form)=>{await api("/api/recover",Object.fromEntries(data));showLogin();form.reset();notice("Senha alterada. Código consumido; entre com a nova senha.");});
handle("contact-form",async(data,form)=>{await api("/api/contacts",{name:data.get("name"),phone:data.get("phone"),permissions:data.getAll("permissions")});form.reset();await refresh();notice("Contato salvo no painel. Configure a autenticação SMS também no Android.");});
handle("master-prepare",async(data,form)=>{const result=await api("/api/master/prepare",{password:data.get("password")});form.reset();challenge=result.challenge;$("master-confirm").hidden=false;notice(`Senha confirmada. Segundo passo disponível até ${date(result.expires_at)}.`);});
handle("master-confirm",async(data,form)=>{const result=await api("/api/master/confirm",{challenge,recovery_code:data.get("recovery_code"),confirmation:data.get("confirmation")});challenge="";form.reset();$("master-confirm").hidden=true;await refresh();notice(`VINGANÇA pendente (${result.id.slice(0,8)}). Código consumido; aguardando Android.`);});
for(const [command,label] of Object.entries(commands)){const button=element("button",label);button.type="button";if(["ROUBADO","SOS","ESCANDALO"].includes(command))button.classList.add("danger");button.addEventListener("click",async()=>{if(!confirm(`Enviar ${command}? A solicitação expira em 120 segundos. ${command==="ESCANDALO"?"O alarme pode aumentar o risco ao proprietário.":""}`))return;button.disabled=true;try{const result=await api("/api/commands",{command,ttl:120});await refresh();notice(`Solicitação ${result.id.slice(0,8)} pendente. Nenhuma execução confirmada ainda.`);}catch(error){notice(error.message,true);}finally{button.disabled=false;}});$("command-buttons").append(button);}
$("refresh").addEventListener("click",()=>refresh().then(()=>notice("Dados atualizados do servidor.")).catch(error=>notice(error.message,true)));
$("load-map").addEventListener("click",()=>{
  if(!mapLocation) return;
  const {latitude:lat,longitude:lon,timestamp}=mapLocation;
  const box=[Math.max(-180,lon-.01),Math.max(-85,lat-.01),Math.min(180,lon+.01),Math.min(85,lat+.01)].join(",");
  const frame=document.createElement("iframe");frame.title=`Última localização, leitura em ${date(timestamp)}`;frame.loading="lazy";frame.referrerPolicy="no-referrer";
  frame.src=`https://www.openstreetmap.org/export/embed.html?bbox=${encodeURIComponent(box)}&layer=mapnik&marker=${encodeURIComponent(`${lat},${lon}`)}`;
  $("map-container").replaceChildren(element("p",`Mapa da leitura de ${date(timestamp)}; precisão ±${Math.round(mapLocation.accuracy)} m. Não representa posição em tempo real.`),frame);
});
$("logout").addEventListener("click",async()=>{try{await api("/api/logout",{});showLogin();notice("Sessão encerrada.");}catch(error){notice(error.message,true);}});
(async()=>{try{const result=await api("/api/session");csrf=result.csrf;await showDashboard();notice("Sessão autenticada.");}catch(error){showLogin();notice(error.message.includes("Sessão expirada")?"Entre para acessar a central.":error.message,error.message!=="Sessão expirada. Entre novamente.");}})();

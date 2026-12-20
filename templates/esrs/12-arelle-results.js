// Arelle Results | Lokale Protokolle für XBRL und iXBRL. Laufzeiten und Meldungen sind keine Freigabe und kein aktueller CI-Status. | logs
const levels=['Fehler','Warnung','Info','Unklassifiziert'];
controls(select('format','Format',['Beide Formate','xbrl','ixbrl'])+select('level','Schweregrad',['Alle Meldungen',...levels]),false);
function render(){
  const all=data.flatMap((d,i)=>Object.entries(d.logs).map(([kind,log])=>({kind,log,i})))
    .filter(r=>!$('format').selectedIndex||r.kind===$('format').value);
  const max=Math.max(0,...all.flatMap(r=>(r.log||[]).map(e=>e.seconds||0)));
  const filtered=[];
  app.innerHTML='<div class="grid">'+all.map(({kind,log,i})=>{
    const title=titles[i]+' · '+kind.toUpperCase();
    let html=`<article><h2>${title}</h2>`;
    if(!log?.length)return html+`<p class="note">${log?'Leeres Protokoll':'Protokoll fehlt'}</p></article>`;
    const entries=log.filter(e=>(!$('level').selectedIndex||e.level===$('level').value)&&matches(e.code,e.message,title));
    for(const e of entries)filtered.push([title,e]);
    html+=`<small>${entries.length} von ${log.length} Meldungen</small><p>`+
      levels.map(l=>pill(`${l}: ${entries.filter(e=>e.level===l).length}`)).join('')+'</p>';
    html+='<h3>Laufzeiten · gesamtes Log</h3>'+log.filter(e=>e.phase).map(e=>
      `${e.phase==='loaded'?'Laden':'Validieren'} · ${fmt(e.seconds)} s${bar(e.seconds,max,colors[i])}`).join('');
    if(!log.some(e=>e.phase==='validated'))html+='<p class="note">Keine Validierungszeit protokolliert.</p>';
    return html+'</article>';
  }).join('')+'</div><article><h2>Meldungen nach Code</h2>'+
    [...countBy(filtered,([,e])=>e.code)].map(([k,n])=>pill(`${k} · ${n}`)).join('')+
    table(['Quelle','Einstufung','Code','Meldung'],filtered.map(([title,e])=>[title,esc(e.level),esc(e.code),esc(e.message)]))+
    '<p>Nur explizite Schweregrade in eckigen Klammern werden klassifiziert. Regelcodes ohne Schweregrad müssen einzeln geprüft werden.</p></article>';
}

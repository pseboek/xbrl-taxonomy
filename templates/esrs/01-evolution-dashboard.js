// Evolution Dashboard | Paketstruktur und Konzepte im direkten Vergleich. Ein Klick auf eine Gruppe zeigt die zugehörigen Elemente. | refs
controls(select('standard','Standard',['Alle Standards',...standards])+select('group','Gruppierung',['Elementart','Datentyp','Periode','Standard']),false);
function compare(rows,interactive){
  return table(['Kennzahl',...titles,'Differenz'],rows.map(([key,a,b])=>{
    const delta=b-a;
    return [interactive?`<button data-key="${esc(key)}">${esc(key)}</button>`:esc(key),
      ...[a,b].map((v,i)=>fmt(v)+bar(v,Math.max(a,b),colors[i])),
      `${delta>0?'+':''}${fmt(delta)} ${a?`(${(delta*100/a).toFixed(1)} %)`:''}`];
  }));
}
function render(){
  const standard=$('standard').selectedIndex?$('standard').value:null;
  const groups=data.map(d=>{
    const map=new Map();
    for(const c of d.concepts){
      if(standard&&!c.standards.includes(standard) || !matches(c.name,c.label,c.type,c.kind,c.standards))continue;
      const keys=[[c.kind],[c.type],[c.period],c.standards.length?c.standards:['Ohne Standard']][$('group').selectedIndex];
      for(const k of keys){if(!map.has(k))map.set(k,[]);map.get(k).push(c)}
    }
    return map;
  });
  const rows=unique(groups.flatMap(g=>[...g.keys()])).map(k=>[k,...groups.map(g=>g.get(k)?.length||0)]);
  app.innerHTML=`<article><h2>Elemente · gefiltert</h2>${compare(rows,true)}
    <p>Mehrfachzuordnung über Presentation und Referenzen möglich. Technische Änderungen sind keine Aussage über Berichtspflichten.</p></article>
    <div id="details"></div><article><h2>Gesamtpakete · ungefiltert</h2>${compare(Object.keys(data[0].metrics).map(k=>[k,...data.map(d=>d.metrics[k])]),false)}</article>`;
  for(const btn of app.querySelectorAll('[data-key]'))btn.onclick=()=>{
    $('details').innerHTML='<div class="split">'+groups.map((g,i)=>`<article><h2>${titles[i]} · ${esc(btn.dataset.key)}</h2>`+
      table(['Konzept','Typ'],(g.get(btn.dataset.key)||[]).map(c=>[esc(c.name),esc(c.type)]))+'</article>').join('')+'</div>';
    $('details').scrollIntoView();
  };
}

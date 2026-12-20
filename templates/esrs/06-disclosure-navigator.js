// Disclosure Navigator | Vom Standard über die Angabe zum Paragraphen, Konzept und berichteten Wert. Externe Rechtsquellen sind separat auswählbar. | refs fields facts
controls(select('source','Quelle',['ESRS','Andere Quellen'])+select('scope','Zuordnung',['Alle','Mit Mapping','Mit Facts','Mehrere Referenzen']));
function render(){
  const d=current(),draft=$('version').selectedIndex, groups=new Map();
  let total=0;
  for(const c of d.concepts){
    if(![true,c.fields.length,c.facts.length,c.refs.length>1][$('scope').selectedIndex])continue;
    for(const ref of c.refs){
      const esrs=ref.Name==='ESRS';
      if(esrs!==!$('source').selectedIndex||!matches(c.name,c.label,c.fields,...Object.values(ref)))continue;
      const s=esrs?(draft?ref.Section:ref.Number)?.replace(/^ESRS (?=[ESG])/,''):ref.Name;
      const key=s||'Ohne Standard',req=(esrs&&!draft?ref.Section:ref.Number)||'Ohne Angabe';
      if(!groups.has(key))groups.set(key,new Map());
      const reqs=groups.get(key);
      if(!reqs.has(req))reqs.set(req,[]);
      reqs.get(req).push({c,ref});
      total++;
    }
  }
  const sorted=items=>[...items].sort(([a],[b])=>a.localeCompare(b,'de',{numeric:true}));
  app.innerHTML=`<article><h2>${fmt(total)} Referenzen · ${groups.size} Gruppen</h2>
    ${d.report?'':'<p>Keine Instanz vorhanden.</p>'}${sorted(groups).map(([s,reqs])=>{
      const count=[...reqs.values()].reduce((n,r)=>n+r.length,0);
      return `<details ${groups.size===1?'open':''}><summary>${esc(s)} ${pill(count)}${bar(count,total)}</summary>`+
        sorted(reqs).map(([req,list])=>`<details ${reqs.size===1?'open':''}><summary>${esc(req)} · ${list.length}</summary>`+
          table(['Absatz','Quelle','Konzept / Feld','Facts'],list.sort((a,b)=>String(a.ref.Paragraph).localeCompare(String(b.ref.Paragraph),'de',{numeric:true})).map(({ref,c})=>[
            esc([ref.Paragraph,ref.Subparagraph].filter(Boolean).join(' ')||'–'),reference(ref),
            esc(c.name)+c.fields.map(pill).join(''),c.facts.map(f=>pill(`${f.context}: ${f.value} ${f.unit}`)).join('')||'–']))+
          '</details>').join('')+'</details>';
    }).join('')}</article>`;
}

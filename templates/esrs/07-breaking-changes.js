// Breaking Changes | Technische Prüfliste für Mappings. Verglichen werden lokale Namen, Typen, Perioden, Enumerationen und lokale Dimensionsnetze. | fields axes members attrs
const changes=migration().filter(r=>r.a).map(({a,b,proof})=>{
  const diff=[];
  if(!b)diff.push(['Zuordnung',a.name,'Kein Treffer']);
  else{
    function check(label,x,y){if(x!==y)diff.push([label,x,y])}
    check('Name',a.name,b.name);
    check('Typ',a.type,b.type);
    check('Periode',a.period,b.period);
    check('Art',a.kind,b.kind);
    check('Domain',a.attrs.domain,b.attrs.domain);
    check('Enumeration',a.members.join(', '),b.members.join(', '));
    for(const axis of unique([...Object.keys(a.axes),...Object.keys(b.axes)])){
      check('Achse · '+axis,a.axes[axis]?.join(', ')|| (axis in a.axes?'vorhanden':'–'),
        b.axes[axis]?.join(', ')|| (axis in b.axes?'vorhanden':'–'));
    }
  }
  return {a,b,proof,diff};
});
controls(select('filter','Auswahl',['Mit Mapping','Alle Elemente','Gemeinsames Projektfeld'])+
  select('change','Änderung',['Alle Unterschiede','Zuordnung','Name','Typ','Periode','Art','Domain','Enumeration','Achse']),false);
function render(){
  const rows=changes.filter(({a,b,proof,diff})=>[a.fields.length,true,proof==='Projektfeld'][$('filter').selectedIndex]&&
    diff.some(([k])=>!$('change').selectedIndex||k.startsWith($('change').value))&&matches(a.name,b?.name,a.fields,a.label));
  const counts=countBy(rows.flatMap(r=>unique(r.diff.map(([k])=>k.split(' · ')[0]))),x=>x);
  app.innerHTML=`<p class="note">Der Namespace wechselt immer. Kandidaten und fehlende Treffer erfordern fachliche Prüfung. Achsen sind über lokale all-Bindungen vereinigt; keine vollständige XDT-Prüfung.</p>
    <article><h2>${fmt(rows.length)} Prüffälle</h2><div class="grid">${[...counts].map(([k,n])=>`<div>${esc(k)} · ${n}${bar(n,rows.length,'#bc603e')}</div>`).join('')}</div></article>
    <article>${table(['Set 1 / Mapping','Draft / Nachweis','Änderungen'],rows.map(({a,b,proof,diff})=>[
      esc(a.name)+a.fields.map(pill).join(''),esc(b?.name||'–')+pill(proof),
      `<details><summary>${esc(unique(diff.map(([k])=>k.split(' · ')[0])).join(', '))}</summary>`+
      diff.map(([k,x,y])=>`<p><b>${esc(k)}</b><br>${esc(x||'–')} → ${esc(y||'–')}</p>`).join('')+'</details>']))}</article>`;
}

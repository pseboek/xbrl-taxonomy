// Concept 360° | Von einem Konzept zu Labels, Linkbases, Mapping, Facts und XSD. Versionswechsel über gemeinsame Projektfelder. | refs labels xml attrs fields facts links formulas
controls(select('kind','Elementart',['Alle Arten',...unique(data.flatMap(d=>d.concepts.map(c=>c.kind)))]));
const fields=data.map(d=>indexBy(d,'fields'));
function jump(version,name){
  $('version').selectedIndex=version;
  $('kind').selectedIndex=0;
  $('q').value=name;
  render();
}
function render(){
  const d=current(),v=$('version').selectedIndex;
  const list=d.concepts.filter(c=>(!$('kind').selectedIndex||c.kind===$('kind').value)&&matches(c.name,c.label,c.fields,c.standards,c.type));
  list.sort((a,b)=>Number(b.name===$('q').value)-Number(a.name===$('q').value)||b.fields.length-a.fields.length);
  app.innerHTML=`<article><small>${fmt(list.length)} Treffer</small> ${select('concept','Konzept',list.map(c=>c.name))}</article><div id="detail"></div>`;
  if(!list.length)return;
  function show(){
    const c=list[$('concept').selectedIndex], rows=[];
    const button=(n,i)=>`<button data-name="${esc(n)}" data-version="${i}">${esc(n)}</button>`;
    for(const other of d.concepts)for(const [rel,target,role,weight] of other.links){
      if(other===c||target===c.name)rows.push([esc(rel)+(weight?' × '+esc(weight):''),other===c?'→':'←',button(other===c?target:other.name,v),esc(role)]);
    }
    const cross=c.fields.flatMap(f=>(fields[1-v].get(f)||[]).map(x=>button(x.name,1-v)));
    $('detail').innerHTML=`<article><small>${esc(c.kind)} · ${esc(d.date)}</small><h2>${esc(c.label)}</h2>
      ${[c.type,c.period,...c.standards].map(pill).join('')}<p>esrs:${esc(c.name)}</p>
      <div class="split"><div><h3>Projektfelder</h3>${c.fields.map(pill).join('')||'–'}</div>
      <div><h3>${titles[1-v]} · gleiches Feld</h3>${cross.join('')||'Keine Zuordnung'}</div></div>
      <h3>Instanz</h3>${d.report?table(['Kontext','Wert','Einheit'],c.facts.map(f=>[esc(f.context),esc(f.value),esc(f.unit)])):'Keine Instanz'}
      <h3>Referenzen</h3>${c.refs.map(r=>`<p>${reference(r)}</p>`).join('')||'–'}
      <h3>Direkte Beziehungen · ${rows.length}</h3>${table(['Arcrole','Richtung','Konzept','Rolle'],rows)}
      <h3>QName-Fundstellen in Formula-Dateien</h3>${c.formulas.map(pill).join('')||'Keine'}
      <details><summary>Labels und XSD-Deklaration</summary>${table(['Rolle','Label'],Object.entries(c.labels).map(r=>r.map(esc)))}
      <pre>${esc(c.xml)}</pre></details></article>`;
    for(const b of app.querySelectorAll('[data-name]'))b.onclick=()=>{jump(+b.dataset.version,b.dataset.name);scrollTo(0,0)};
  }
  $('concept').onchange=show;
  show();
}

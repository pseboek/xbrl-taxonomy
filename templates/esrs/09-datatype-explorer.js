// Datatype & Unit Explorer | Datentypen und Perioden der berichtbaren Konzepte im Vergleich. Einheiten stammen ausschließlich aus den Instanzen. | facts
controls(select('group','Gruppierung',['Datentyp','Kategorie','Periodentyp','Einheit je Fact'])+
  select('standard','Standard',['Alle Standards',...standards]),false);
function category(c){
  if(numeric(c))return 'Numerisch';
  if(c.type.includes('enumeration'))return c.type.includes('Set')?'Mehrfachauswahl':'Einfachauswahl';
  if(/string|textBlock/.test(c.type))return 'Text';
  if(/date|gYear/.test(c.type))return 'Datum / Jahr';
  return c.type;
}
function render(){
  const mode=$('group').selectedIndex;
  const sets=data.map(d=>{
    const groups=new Map();
    for(const c of d.concepts){
      if(c.kind!=='Datenpunkt'||$('standard').selectedIndex&&!c.standards.includes($('standard').value))continue;
      for(const f of mode===3?c.facts:[null]){
        const key=[c.type,category(c),c.period,f?.unit||'Ohne Einheit'][mode];
        if(!matches(c.name,c.label,c.type,key,c.period))continue;
        if(!groups.has(key))groups.set(key,[]);
        groups.get(key).push([esc(c.name),esc(c.type),esc(c.period),esc(f?.context||'–')]);
      }
    }
    return groups;
  });
  const keys=unique(sets.flatMap(g=>[...g.keys()]));
  const count=(i,k)=>sets[i].get(k)?.length||0;
  const max=Math.max(1,...keys.flatMap(k=>[count(0,k),count(1,k)]));
  keys.sort((a,b)=>count(0,b)+count(1,b)-count(0,a)-count(1,a));
  app.innerHTML=`<article><h2>${mode===3?'Facts je Einheit':'Datenpunkte'} · ${keys.length} Gruppen</h2>`+
    table(['Gruppe',...titles],keys.map((k,j)=>[`<button data-key="${j}">${esc(k)}</button>`,
      ...sets.map((g,i)=>mode===3&&!data[i].report?'Instanz fehlt':fmt(count(i,k))+bar(count(i,k),max,colors[i]))]))+
    '</article><div class="split" id="details"></div>';
  function show(k){
    $('details').innerHTML=sets.map((g,i)=>`<article><h2>${titles[i]} · ${esc(k)}</h2>`+
      table(['Konzept','Typ','Periode','Kontext'],g.get(k)||[])+'</article>').join('');
  }
  if(keys.length)show(keys[0]);
  for(const b of app.querySelectorAll('button'))b.onclick=()=>{show(keys[b.dataset.key]);$('details').scrollIntoView()};
}

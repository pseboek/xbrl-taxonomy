// Report Coverage | Vom XSD-Element zum berichteten Konzept. Der Trichter zählt Konzepte, nicht Pflichten. Beispielwerte und vorhandene Instanz können aus unterschiedlichen Läufen stammen. | fields scope filled facts
controls(select('standard','Standard',['Alle Standards',...standards]),false);
function render(){
  app.innerHTML='<div class="split" id="funnels"></div><article id="results">Stufe anklicken, um die zugehörigen Konzepte zu prüfen.</article>';
  data.forEach((d,i)=>{
    const all=d.concepts.filter(c=>(!$('standard').selectedIndex||c.standards.includes($('standard').value))&&matches(c.name,c.label,c.fields));
    const items=all.filter(c=>c.kind==='Datenpunkt'),mapped=items.filter(c=>c.fields.length);
    const scope=mapped.filter(c=>c.scope.length),filled=scope.filter(c=>c.scope.some(f=>c.filled.includes(f)));
    const stages=[['XSD-Elemente',all],['Berichtbare Items',items],['Mit Mapping',mapped],
      ['Projekt-Scope · requiredFields',scope],['Mit Beispielwert im Scope',filled]];
    const reported=all.filter(c=>c.facts.length);
    if(d.report)stages.push(['Davon in Instanz',filled.filter(c=>c.facts.length)]);
    const pane=document.createElement('article');
    $('funnels').append(pane);
    pane.innerHTML=`<h2>${titles[i]}</h2>`+stages.map(([label,list],j)=>`
      <button data-step="${j}" style="width:100%;text-align:center;margin-bottom:6px">${label} · ${fmt(list.length)}
      <span class="bar"><i style="margin:auto;background:${colors[i]};width:${100*list.length/(all.length||1)}%"></i></span></button>`).join('')+
      (d.report?`<h3>Instanz unabhängig vom Trichter</h3><button data-step="${stages.length}">${reported.length} Konzepte · ${reported.reduce((n,c)=>n+c.facts.length,0)} Facts</button>
      <button data-step="${stages.length+1}">Scope ohne Fact · ${scope.filter(c=>!c.facts.length).length}</button>`:'<p class="note">Instanz fehlt</p>');
    stages.push(['Gesamte Instanz',reported],['Scope ohne Fact',scope.filter(c=>!c.facts.length)]);
    for(const btn of pane.querySelectorAll('button'))btn.onclick=()=>{
      const [label,list]=stages[btn.dataset.step];
      $('results').innerHTML=`<h2>${titles[i]} · ${label}</h2>`+table(['Konzept','Mapping','Scope','Beispielwert im Feld','Facts'],list.map(c=>[
        esc(c.name),esc(c.fields.join(', ')),esc(c.scope.join(', ')),esc(c.filled.join(', ')),
        d.report?c.facts.map(f=>pill(`${f.value} ${f.unit} · ${f.context}`)).join('')||'–':'Instanz fehlt']));
      $('results').scrollIntoView();
    };
  });
}

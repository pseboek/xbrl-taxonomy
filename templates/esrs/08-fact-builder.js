// Fact Builder | Interaktiver Entwurf eines XBRL-Facts mit Kontext und XML-Vorschau. Lokale Vorprüfung, keine Arelle-Validierung. | attrs fields members axes links
controls();
const units={
  monetary:['iso4217:EUR','iso4217:USD'],energy:['uom:kWh','uom:MWh'],volume:['uom:m3'],
  mass:['uom:kg','uom:t'],area:['uom:m2'],ghgEmissions:['uom:tCO2e']
};
function render(){
  const d=current(), concepts=d.concepts.filter(c=>c.kind==='Datenpunkt'&&matches(c.name,c.label,c.fields,c.type));
  concepts.sort((a,b)=>Number(b.fields.includes('climate.scope1GrossEmissions'))-Number(a.fields.includes('climate.scope1GrossEmissions')));
  app.innerHTML=`<article>${select('concept','Konzept',concepts.map(c=>c.name))} · ${concepts.length} Treffer</article><div id="editor"></div>`;
  if(!concepts.length)return;
  function build(){
    const c=concepts[$('concept').selectedIndex],type=c.type.split(':').pop().replace(/ItemType$/,'');
    const duration=c.period==='duration',num=numeric(c),ratio=type.endsWith('PerMonetary');
    const enumeration=type.startsWith('enumeration'),multi=type==='enumerationSet';
    const input=(id,t,v,label)=>`<input id="${esc(id)}" type="${t}" value="${v}" aria-label="${esc(label)}">`;
    const value=enumeration?select('value','Member',c.members):type==='boolean'?select('value','Wert',['true','false']):
      type==='date'?input('value','date','2025-12-31','Wert'):input('value','text',num?'100':type==='gYear'?'2025':'','Wert');
    const choices=units[type.replace('PerMonetary','')]||['xbrli:pure'];
    const dimensions=Object.keys(c.axes);
    $('editor').innerHTML=`<div class="split"><article><h2>${esc(c.label)}</h2>${pill(c.type)} ${pill(c.period)}
      <p>Beispielhafte Einheiten · Dezimalpunkt verwenden</p>
      <div class="tools">Entity ${input('entity','text','Beispiel AG','Entity')}</div>
      <div class="tools">${duration?'Start '+input('start','date','2025-01-01','Start'):''}
      ${duration?'Ende':'Stichtag'} ${input('end','date','2025-12-31',duration?'Ende':'Stichtag')}</div>
      <div class="tools">${multi?'Werte (Mehrfachauswahl)':'Wert'} ${value}</div>
      ${num?`<div class="tools">Einheit ${select('unit','Einheit',choices)}${ratio?' / EUR':''} Dezimalstellen ${input('dec','number','2','Dezimalstellen')}</div>`:''}
      <h3>Optionale Achsen · ${dimensions.length}</h3>
      <div class="tools">${select('axis','Achse',dimensions)}<button id="add">+ Hinzufügen</button></div>
      <div id="axes"></div><p>Vereinigte lokale all-Bindungen. Kombinationen, Pflichtachsen und externe Werte separat prüfen.</p>
      </article><article><h2>XML-Vorschau</h2><div id="status" role="status"></div><pre id="xml"></pre></article></div>`;
    if(multi)$('value').multiple=true;
    const selected=new Map();
    $('add').disabled=!dimensions.length;
    $('add').onclick=()=>{
      const axis=$('axis').value;
      if(selected.has(axis)){selected.get(axis).input.focus();return}
      const a=d.concepts.find(n=>n.name===axis);
      const ref=a.attrs.typedDomainRef;
      const typed=ref&&d.concepts.find(n=>n.attrs.id===ref.split('#')[1])?.name;
      const defaults=a.links.filter(l=>l[0]==='dimension-default').map(l=>l[1]);
      const members=c.axes[axis].filter(n=>!defaults.includes(n));
      const row=document.createElement('div');
      row.className='tools';
      row.innerHTML=esc(axis)+(typed?input('typed-'+axis,'text','',axis):select('member-'+axis,axis,members))+'<button>Entfernen</button>';
      $('axes').append(row);
      selected.set(axis,{typed,input:row.querySelector('input,select')});
      row.querySelector('button').onclick=()=>{selected.delete(axis);row.remove();preview()};
      preview();
    };
    function preview(){
      const entity=$('entity').value.trim(),end=$('end').value,start=$('start')?.value;
      const ns=`https://xbrl.efrag.org/taxonomy/esrs/${d.date}`;
      const val=enumeration?Array.from($('value').selectedOptions,o=>ns+'#'+o.value).sort().join(' '):$('value').value;
      const errors=[],axes=[];
      if(!entity||!end||(duration&&(!start||start>end)))errors.push('Entity und Zeitraum prüfen.');
      if(!val.trim())errors.push(enumeration?'Kein lokaler Member ausgewählt oder Domain extern.':'Wert fehlt.');
      if(num&&(!/^[+-]?(?:\d+\.?\d*|\.\d+)$/.test(val)||!/^-?\d+$/.test($('dec').value)))errors.push('Zahl oder Dezimalstellen ungültig.');
      if(type==='integer'&&!/^[+-]?\d+$/.test(val))errors.push('Ganze Zahl erforderlich.');
      if(type==='gYear'&&!/^\d{4}$/.test(val))errors.push('Vierstelliges Jahr erforderlich.');
      for(const [axis,{typed,input}] of selected){
        if(!input.value.trim())errors.push(`${axis}: Wert fehlt oder keine lokalen Members.`);
        axes.push(typed?`<xbrldi:typedMember dimension="esrs:${axis}"><esrs:${typed}>${esc(input.value)}</esrs:${typed}></xbrldi:typedMember>`:
          `<xbrldi:explicitMember dimension="esrs:${axis}">esrs:${input.value}</xbrldi:explicitMember>`);
      }
      $('status').textContent=errors.join(' ')||'Eingaben vollständig · Validierung ausstehend';
      if(errors.length){$('xml').textContent='';return}
      const measure=num?`<xbrli:measure>${$('unit').value}</xbrli:measure>`:'';
      const unit=ratio?`<xbrli:divide><xbrli:unitNumerator>${measure}</xbrli:unitNumerator><xbrli:unitDenominator><xbrli:measure>iso4217:EUR</xbrli:measure></xbrli:unitDenominator></xbrli:divide>`:measure;
      $('xml').textContent=`<xbrli:xbrl xmlns:xbrli="http://www.xbrl.org/2003/instance"
 xmlns:xbrldi="http://xbrl.org/2006/xbrldi" xmlns:esrs="${ns}"
 xmlns:link="http://www.xbrl.org/2003/linkbase" xmlns:xlink="http://www.w3.org/1999/xlink"
 xmlns:uom="http://www.xbrl.org/2009/utr" xmlns:iso4217="http://www.xbrl.org/2003/iso4217">
 <link:schemaRef xlink:type="simple" xlink:href="${ns}/${d===data[0]?'esrs_all':'esrs'}.xsd"/>
 <xbrli:context id="c1">
  <xbrli:entity><xbrli:identifier scheme="https://example.org/entities">${esc(entity)}</xbrli:identifier></xbrli:entity>
  <xbrli:period>${duration?`<xbrli:startDate>${start}</xbrli:startDate><xbrli:endDate>${end}</xbrli:endDate>`:`<xbrli:instant>${end}</xbrli:instant>`}</xbrli:period>
  ${axes.length?`<xbrli:scenario>${axes.join('')}</xbrli:scenario>`:''}
 </xbrli:context>
 ${num?`<xbrli:unit id="u1">${unit}</xbrli:unit>`:''}
 <esrs:${c.name} contextRef="c1"${num?` unitRef="u1" decimals="${$('dec').value}"`:''}>${esc(val)}</esrs:${c.name}>
</xbrli:xbrl>`;
    }
    $('editor').oninput=preview;
    preview();
  }
  $('concept').onchange=build;
  build();
}

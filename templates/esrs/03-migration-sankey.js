// Migration Sankey | Verbindungen nach Projektfeld oder identischem Namen bzw. Label. Bandbreite = Anzahl Zuordnungen, nicht fachliche Gleichwertigkeit. | fields
const pairs=migration(), proofs=unique(pairs.map(r=>r.proof));
controls(select('proof','Nachweis',['Alle Nachweise',...proofs])+select('mode','Gruppierung',['Elementart','Erster Standard']),false);
function render(){
  const key=c=>!c?'Ohne Treffer':$('mode').selectedIndex?c.standards[0]||'Ohne Standard':c.kind;
  const rows=pairs.filter(({a,b,proof})=>(!$('proof').selectedIndex||$('proof').value===proof)&&matches(a?.name,b?.name,a?.fields,b?.fields,a?.label,b?.label));
  const groups=new Map();
  for(const row of rows){
    const k=[key(row.a),key(row.b),row.proof].join('|');
    if(!groups.has(k))groups.set(k,[]);
    groups.get(k).push(row);
  }
  const sides=['a','b'].map(s=>countBy(rows,r=>key(r[s])));
  const scale=440/(rows.length||1),height=490+Math.max(...sides.map(s=>s.size))*14;
  let svg='',paths='';
  const offsets=sides.map((side,i)=>{
    let y=24;
    const map=new Map();
    for(const [k,n] of side){
      map.set(k,y);
      svg+=`<rect x="${i?750:200}" y="${y}" width="10" height="${n*scale}" fill="${colors[i]}"/>
        <text x="${i?770:190}" y="${y+n*scale/2+4}" text-anchor="${i?'start':'end'}" font-size="13">${esc(k)} · ${n}</text>`;
      y+=n*scale+14;
    }
    return map;
  });
  const palette=['#7964cb','#e9a442','#9bacc1','#d4775c','#088878'];
  const color=k=>palette[proofs.indexOf(k)];
  for(const [k,group] of groups){
    const [a,b,p]=k.split('|'),u=offsets[0].get(a),v=offsets[1].get(b),h=group.length*scale;
    paths+=`<path data-click="${esc(k)}" fill="${color(p)}" opacity=".62" d="M210 ${u} C480 ${u} 480 ${v} 750 ${v} v${h} C480 ${v+h} 480 ${u+h} 210 ${u+h} Z"><title>${esc(a)} → ${esc(b)} · ${esc(p)} · ${group.length}</title></path>`;
    offsets[0].set(a,u+h);offsets[1].set(b,v+h);
  }
  app.innerHTML=`<article><h2>Set 1 → Revised Draft · ${fmt(rows.length)}</h2>
    ${proofs.map(k=>`<span style="color:${color(k)}">●</span> ${esc(k)} `).join('')}
    ${rows.length?`<svg role="group" aria-label="Zuordnungen von Set 1 zum Revised Draft" viewBox="0 0 960 ${height}">${paths+svg}</svg>`:'Keine Treffer'}
    <p>Band anklicken für Details. Fehlende Zuordnung bedeutet nicht neu oder entfallen.</p></article><article id="rows"></article>`;
  function show(list){
    $('rows').innerHTML=table([...titles,'Nachweis'],list.map(({a,b,proof})=>[esc(a?.name||'–'),esc(b?.name||'–'),esc(proof)+' '+esc(a?.fields.filter(f=>b?.fields.includes(f)).join(', '))]));
  }
  show(rows);
  for(const p of app.querySelectorAll('path')){
    p.setAttribute('role','button');
    p.setAttribute('tabindex','0');
    p.onclick=()=>{show(groups.get(p.dataset.click));$('rows').scrollIntoView()};
    p.onkeydown=e=>{
      if(e.key==='Enter'||e.key===' '){
        e.preventDefault();
        p.onclick();
      }
    };
  }
}

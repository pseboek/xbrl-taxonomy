// Dimension Chord | Gemeinsame Verwendung lokaler Achsen je Hypercube und Rolle. Linienbreite zeigt die Häufigkeit. Achse oder Verbindung anklicken. | links
controls('<label>Mindestens <input id="min" type="number" min="1" value="1" style="width:80px"> gemeinsame Netze</label>');
function render(){
  const pairs=new Map();
  for(const cube of current().concepts.filter(c=>c.kind==='Hypercube')){
    const axes=new Map();
    for(const [rel,name,role] of cube.links){
      if(rel!=='hypercube-dimension')continue;
      if(!axes.has(role))axes.set(role,new Set());
      axes.get(role).add(name);
    }
    for(const [role,set] of axes){
      const names=[...set].sort();
      names.forEach((a,i)=>{
        for(const b of names.slice(i+1)){
          const k=a+'|'+b;
          if(!pairs.has(k))pairs.set(k,{a,b,cubes:[]});
          pairs.get(k).cubes.push({name:cube.name,role});
        }
      });
    }
  }
  const rows=[...pairs.values()].filter(r=>r.cubes.length>=+$('min').value&&matches(r.a,r.b,...r.cubes.map(c=>c.name)))
    .sort((a,b)=>b.cubes.length-a.cubes.length);
  const names=unique(rows.flatMap(r=>[r.a,r.b]));
  const pos=names.map((name,i)=>{
    const t=2*Math.PI*i/names.length;
    return {x:300+239*Math.cos(t),y:300+239*Math.sin(t),color:paletteESRS[i%8],name};
  });
  const links=rows.map(({a,b,cubes},i)=>{
    const s=pos[names.indexOf(a)],t=pos[names.indexOf(b)];
    return `<path data-click="${i}" d="M${s.x},${s.y} Q300,300 ${t.x},${t.y}" stroke="${s.color}" fill="none"
      stroke-width="${1+11*cubes.length/rows[0].cubes.length}" opacity=".35"><title>${esc(a)} ↔ ${esc(b)} · ${cubes.length}</title></path>`;
  });
  const dots=pos.map(({x,y,color,name},i)=>`<g data-axis="${i}" style="cursor:pointer">
    <title>${esc(name)}</title><circle cx="${x}" cy="${y}" r="${Math.min(13,675/names.length)}" fill="${color}"/>
    <text text-anchor="middle" font-size="11" x="${300+(x-300)*1.1}" y="${304+(y-300)*1.1}">${i+1}</text></g>`);
  function axis(n){return `<button data-axis="${names.indexOf(n)}">${names.indexOf(n)+1} · ${esc(n)}</button>`}
  app.innerHTML=`<div class="split"><article><h2>${names.length} Achsen · ${rows.length} Paare</h2>
    <svg role="img" aria-label="Gemeinsame Netze der Achsenpaare, Details in der Tabelle" viewBox="0 0 600 600">${links.join('')+dots.join('')}</svg><button id="clear">Alle Paare</button></article>
    <article id="pairs"></article></div>`;
  function show(list){
    $('pairs').innerHTML=table(['Achse A','Achse B','Netze'],list.map(({a,b,cubes})=>[axis(a),axis(b),
      `<details ${list.length===1?'open':''}><summary>${cubes.length}</summary>${cubes.map(c=>`<p>${esc(c.name)} · ${esc(c.role)}</p>`).join('')}</details>`]));
    const highlighted=new Set(list);
    app.querySelectorAll('path').forEach((el,i)=>el.style.opacity=highlighted.has(rows[i]) ? (list===rows ? .35 : .85) : .035);
  }
  app.onclick=e=>{
    const el=e.target.closest('[data-click],[data-axis],#clear');
    if(!el)return;
    if(el.id==='clear')show(rows);
    else if(el.hasAttribute('data-axis'))show(rows.filter(r=>[r.a,r.b].includes(names[el.dataset.axis])));
    else show([rows[el.dataset.click]]);
  };
  show(rows);
}

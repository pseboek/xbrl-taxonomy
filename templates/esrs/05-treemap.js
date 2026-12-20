// Treemap | Flächen proportional zum gewählten Gewicht je Version. Farben unterscheiden Gruppen. Kacheln öffnen die nächste Ebene. | refs fields facts
const drawTiles=hierarchy(root=>{
  let svg='';
  function tile(items,x,y,w,h,total){
    if(items.length===1){
      const {node,index}=items[0];
      const name=node.key.length*8>w-12?node.key.slice(0,Math.max(1,w/8-3))+'…':node.key;
      svg+=`<g data-click="${index}"><title>${esc(node.key)} · ${node.weight} (${(100*node.weight/root.weight).toFixed(1)} %)</title>
        <rect x="${x}" y="${y}" width="${w}" height="${h}" fill="${paletteESRS[index%8]}" stroke="white"/>
        ${w>60&&h>48?`<text x="${x+8}" y="${y+21}" fill="white" font-size="13">${esc(name)}
        <tspan x="${x+8}" dy="19">${fmt(node.weight)}</tspan></text>`:''}</g>`;
      return;
    }
    let sum=items[0].node.weight,cut=1;
    while(cut<items.length-1 && sum+items[cut].node.weight/2<total/2)sum+=items[cut++].node.weight;
    const dx=w>=h?w*sum/total:0,dy=w<h?h*sum/total:0;
    tile(items.slice(0,cut),x,y,dx||w,dy||h,sum);
    tile(items.slice(cut),x+dx,y+dy,w-dx,h-dy,total-sum);
  }
  const items=[...root.children.values()].map((node,index)=>({node,index})).sort((a,b)=>b.node.weight-a.node.weight);
  tile(items,0,0,550,400,root.weight);
  return `<svg viewBox="0 0 550 400">${svg}</svg>`;
});
function render(){drawTiles()}

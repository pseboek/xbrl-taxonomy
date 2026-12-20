// Sunburst Explorer | Von Themenbereichen über Standards und Angaben bis zu Typen und einzelnen Elementen. Segment zum Zoomen auswählen. | refs fields facts
const drawRings=hierarchy(root=>{
  const point=(r,a)=>`${250+r*Math.sin(a)} ${250-r*Math.cos(a)}`;
  let svg='';
  function ring(parent,start,end,route=[],color=''){
    let a=start,j=0;
    for(const n of parent.children.values()){
      const b=a+(end-start)*n.weight/parent.weight;
      const r=55+route.length*61,R=r+59,large=Number(b-a>Math.PI);
      const fill=color||paletteESRS[j%8],next=[...route,j++];
      svg+=`<path data-click="${next}" fill="${fill}" fill-opacity="${1-.19*route.length}" stroke="white" stroke-width=".5"
        d="M${point(r,a)} L${point(R,a)} A${R} ${R} 0 ${large} 1 ${point(R,b)} L${point(r,b)} A${r} ${r} 0 ${large} 0 ${point(r,a)}Z">
        <title>${esc(n.key)} · ${n.weight}</title></path>`;
      if(next.length<3)ring(n,a,b,next,fill);
      a=b;
    }
  }
  ring(root,0,Math.PI*2-.00001);
  return `<svg viewBox="0 0 500 500">${svg}<text x="250" y="257" text-anchor="middle" font-size="21">${fmt(root.weight)}</text></svg>`;
});
function render(){drawRings()}

const themeColorCache=new Map();
const distinctThemePalette=[
    '#0B5FFF','#FF6B00','#00A878','#D7263D','#7B61FF','#1F8A70','#C1121F','#118AB2','#F4A261','#3A86FF',
    '#8338EC','#06D6A0','#EF476F','#2B2D42','#E76F51','#2A9D8F','#264653','#B5179E','#4CC9F0','#FB8500',
    '#43AA8B','#F94144','#277DA1','#90BE6D','#F3722C','#577590','#9D4EDD','#F72585','#4361EE','#3A0CA3',
    '#4D908E','#BC4749','#1D3557','#E63946','#8D99AE','#A7C957','#6A4C93','#1982C4','#FF595E','#FFCA3A',
    '#8AC926','#1982C4','#6A4C93','#FF924C','#52B788','#D00000','#00B4D8','#9B5DE5'
];
let selectedNode='';
function normalize(t){return (t||'').toLowerCase();}
function stableHash(text){let h=2166136261;for(let i=0;i<text.length;i++){h^=text.charCodeAt(i);h=(h*16777619)>>>0;}return h>>>0;}
function layerRank(layer){const order=['presentation','definition','dimension','calculation','label','reference','other'];const idx=order.indexOf(layer);return idx<0?order.length:idx;}
function setSvgVisible(el,visible){el.style.display=visible?'':'none';}
function curvePath(p1,p2,bend){const mx=(p1.x+p2.x)/2,my=(p1.y+p2.y)/2;const dx=p2.x-p1.x,dy=p2.y-p1.y;const len=Math.max(1,Math.hypot(dx,dy));const nx=-dy/len,ny=dx/len;const cx=mx+nx*bend,cy=my+ny*bend;return `M ${p1.x.toFixed(2)} ${p1.y.toFixed(2)} Q ${cx.toFixed(2)} ${cy.toFixed(2)} ${p2.x.toFixed(2)} ${p2.y.toFixed(2)}`;}
function fallbackTheme(name){const n=(name||'');const stripped=n.includes('_')?n.substring(n.indexOf('_')+1):n;const m=stripped.match(/^[A-Z]+(?=[A-Z][a-z]|$)|^[A-Z]?[a-z]+|^[a-z]+/);return (m?m[0]:'other').toLowerCase();}
function buildThemeColorMap(){
    const baseThemes=Array.from(new Set(Object.values(nodeMeta).map(m=>(m&&m.theme)?m.theme:'other'))).sort();
    baseThemes.forEach((theme,i)=>{
        if(i<distinctThemePalette.length){
            themeColorCache.set(theme,distinctThemePalette[i]);
            return;
        }
        const overflow=i-distinctThemePalette.length;
        const hue=(overflow*137.508)%360;
        const sat=(overflow%3===0)?82:((overflow%3===1)?74:68);
        const lig=(overflow%2===0)?46:58;
        themeColorCache.set(theme,`hsl(${hue} ${sat}% ${lig}%)`);
    });
}
function colorForTheme(theme){
    const key=(theme&&theme.trim())?theme:'other';
    if(!themeColorCache.has(key)){
        const i=themeColorCache.size;
        if(i<distinctThemePalette.length){
            themeColorCache.set(key,distinctThemePalette[i]);
        } else {
            const overflow=i-distinctThemePalette.length;
            const hue=(overflow*137.508)%360;
            const sat=(overflow%3===0)?82:((overflow%3===1)?74:68);
            const lig=(overflow%2===0)?46:58;
            themeColorCache.set(key,`hsl(${hue} ${sat}% ${lig}%)`);
        }
    }
    return themeColorCache.get(key);
}
function shortName(name,max){return name.length<=max?name:(name.substring(0,max-1)+'…');}
function escHtml(value){return (value||'').replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;').replaceAll('"','&quot;').replaceAll("'",'&#39;');}
function metaFor(name){return nodeMeta[name]||{theme:fallbackTheme(name),search:normalize(name),domains:'-'};}
function setInfo(html){const el=document.getElementById('nodeInfo');if(el)el.innerHTML=html;}
function clearGraphSearch(){const inp=document.getElementById('graphSearch');if(inp){inp.value='';}drawGraph();}
function drawGraph(){
    const svg=document.getElementById('dependencyGraph');
    if(!svg)return;
    svg.innerHTML='';
    const selectedLayers=new Set(Array.from(document.querySelectorAll('.layer-toggle:checked')).map(e=>e.value));
    const showAllLabels=!!(document.getElementById('graphShowLabels')&&document.getElementById('graphShowLabels').checked);
    const clusterThemes=!!(document.getElementById('graphClusterThemes')&&document.getElementById('graphClusterThemes').checked);
    const query=normalize((document.getElementById('graphSearch')||{value:''}).value.trim());
    let layerEdges=edges.filter(e=>selectedLayers.has(e.layer));
    if(!layerEdges.length){
        const ns='http://www.w3.org/2000/svg';
        const t=document.createElementNS(ns,'text');
        t.setAttribute('x','30');t.setAttribute('y','42');t.setAttribute('fill','#5b7086');t.setAttribute('font-size','15');
        t.textContent='Keine Kanten fuer die aktuell gewaehlten Layer.';
        svg.appendChild(t);
        setInfo('Keine Daten fuer die aktuelle Layer-Auswahl.');
        const legend=document.getElementById('themeLegend');if(legend)legend.innerHTML='';
        return;
    }

    const adjAll=new Map();
    layerEdges.forEach(e=>{if(!adjAll.has(e.s))adjAll.set(e.s,new Set());if(!adjAll.has(e.t))adjAll.set(e.t,new Set());adjAll.get(e.s).add(e.t);adjAll.get(e.t).add(e.s);});

    let focusNodes=[];
    if(query){
        const candidates=Array.from(adjAll.keys()).filter(n=>{const meta=metaFor(n);return normalize(meta.search).includes(query) || normalize(n).includes(query);});
        focusNodes=candidates;
        const hits=new Set(candidates);
        const keep=new Set(candidates);
        candidates.forEach(n=>adjAll.get(n).forEach(m=>keep.add(m)));
        const direct=e=>hits.has(e.s)||hits.has(e.t);
        layerEdges=layerEdges.filter(e=>keep.has(e.s)||keep.has(e.t))
            .sort((a,b)=>Number(direct(b))-Number(direct(a)));
    }

    const byLayer=new Map();
    layerEdges.forEach(e=>{if(!byLayer.has(e.layer))byLayer.set(e.layer,[]);byLayer.get(e.layer).push(e);});
    const sampledEdges=[];
    const activeLayerOrder=Array.from(selectedLayers).sort();
    const perLayerBudget=query?110:70;
    const totalBudget=query?420:280;
    for(const layer of activeLayerOrder){
        const arr=byLayer.get(layer)||[];
        for(let i=0;i<arr.length && i<perLayerBudget && sampledEdges.length<totalBudget;i++){
            sampledEdges.push(arr[i]);
        }
    }
    const effectiveEdges=sampledEdges.length?sampledEdges:layerEdges;
    const names=new Map();
    effectiveEdges.forEach(e=>{if(!names.has(e.s))names.set(e.s,names.size);if(!names.has(e.t))names.set(e.t,names.size);});
    const nodes=Array.from(names.keys());
    const idx=new Map(nodes.map((n,i)=>[n,i]));
    const filteredEdges=effectiveEdges.filter(e=>idx.has(e.s)&&idx.has(e.t));
    if(!filteredEdges.length){
        setInfo('Suche hat keine Kanten im aktuellen Layer-Sample gefunden.');
        const legend=document.getElementById('themeLegend');if(legend)legend.innerHTML='';
        return;
    }

    const ns='http://www.w3.org/2000/svg';
    const g=document.createElementNS(ns,'g');
    svg.appendChild(g);
    const width=1800,height=980,pad=52;
    let seed=1337;
    const rand=()=>{seed=(seed*1664525+1013904223)>>>0;return seed/4294967296;};
    const degree=new Array(nodes.length).fill(0);
    filteredEdges.forEach(e=>{degree[idx.get(e.s)]++;degree[idx.get(e.t)]++;});

    const themeByNode=new Map(nodes.map(n=>[n,metaFor(n).theme]));
    const distinctThemes=Array.from(new Set(Array.from(themeByNode.values()))).sort();
    const anchorByTheme=new Map();
    const ringRadius=Math.min(width,height)*0.34;
    distinctThemes.forEach((theme,i)=>{
        const angle=(Math.PI*2*i)/Math.max(1,distinctThemes.length)-Math.PI/2;
        anchorByTheme.set(theme,{x:width/2 + Math.cos(angle)*ringRadius,y:height/2 + Math.sin(angle)*ringRadius*0.72});
    });

    const pos=nodes.map((name)=>{
        const anchor=anchorByTheme.get(themeByNode.get(name))||{x:width/2,y:height/2};
        const jitter=28+rand()*46;
        const angle=rand()*Math.PI*2;
        return {
            x:Math.max(pad,Math.min(width-pad,anchor.x+Math.cos(angle)*jitter)),
            y:Math.max(pad,Math.min(height-pad,anchor.y+Math.sin(angle)*jitter)),
            vx:0,
            vy:0
        };
    });

    for(let iter=0;iter<220;iter++){
        const cooling=1-(iter/220);
        for(let i=0;i<pos.length;i++){
            for(let j=i+1;j<pos.length;j++){
                let dx=pos[j].x-pos[i].x,dy=pos[j].y-pos[i].y;
                let d2=dx*dx+dy*dy+0.01;
                let force=Math.min(18,2600/d2);
                let d=Math.sqrt(d2);
                let fx=(dx/d)*force,fy=(dy/d)*force;
                pos[i].vx-=fx;pos[i].vy-=fy;pos[j].vx+=fx;pos[j].vy+=fy;

                const minSep=15+Math.min(7,(Math.max(degree[i],degree[j])*0.12));
                if(d<minSep){
                    const push=(minSep-d)*0.22;
                    const px=(dx/d)*push,py=(dy/d)*push;
                    pos[i].vx-=px;pos[i].vy-=py;pos[j].vx+=px;pos[j].vy+=py;
                }
            }
        }
        for(const e of filteredEdges){
            const si=idx.get(e.s),ti=idx.get(e.t);
            let dx=pos[ti].x-pos[si].x,dy=pos[ti].y-pos[si].y;
            let d=Math.sqrt(dx*dx+dy*dy)+0.001;
            const interTheme=themeByNode.get(e.s)!==themeByNode.get(e.t);
            let target=(interTheme?112:84)+Math.min(66,Math.abs(degree[si]-degree[ti])*1.1);
            let spring=(d-target)*0.011;
            let fx=(dx/d)*spring,fy=(dy/d)*spring;
            pos[si].vx+=fx;pos[si].vy+=fy;pos[ti].vx-=fx;pos[ti].vy-=fy;
        }
        for(let i=0;i<pos.length;i++){
            const nodeName=nodes[i];
            const nodeTheme=themeByNode.get(nodeName);
            const anchor=anchorByTheme.get(nodeTheme)||{x:width/2,y:height/2};
            const gx=(width/2-pos[i].x)*0.0012,gy=(height/2-pos[i].y)*0.0012;
            const tx=(anchor.x-pos[i].x)*(clusterThemes?0.0048:0.0011),ty=(anchor.y-pos[i].y)*(clusterThemes?0.0048:0.0011);
            pos[i].vx=(pos[i].vx+gx+tx)*((0.83-(1-cooling)*0.08));
            pos[i].vy=(pos[i].vy+gy+ty)*((0.83-(1-cooling)*0.08));
            pos[i].x=Math.max(pad,Math.min(width-pad,pos[i].x+pos[i].vx));
            pos[i].y=Math.max(pad,Math.min(height-pad,pos[i].y+pos[i].vy));
        }
    }

    const layerColors={presentation:'#245b8f',calculation:'#be5d00',definition:'#3a7f2a',label:'#6a4c93',reference:'#00798c',dimension:'#7a6a00',other:'#6b7280'};
    const nodeTheme=themeByNode;
    const nodeColor=new Map(nodes.map(n=>[n,colorForTheme(nodeTheme.get(n))]));
    const themeCounts=new Map();
    nodeTheme.forEach(v=>themeCounts.set(v,(themeCounts.get(v)||0)+1));
    const legend=document.getElementById('themeLegend');
    if(legend){
        const top=Array.from(themeCounts.entries()).sort((a,b)=>b[1]-a[1]).slice(0,10);
        legend.innerHTML=top.map(([theme,count])=>`<span class="theme-chip"><span class="dot" style="background:${colorForTheme(theme)}"></span>${theme} (${count})</span>`).join('');
    }

    const adj=new Map();nodes.forEach(n=>adj.set(n,new Set()));
    filteredEdges.forEach(e=>{adj.get(e.s).add(e.t);adj.get(e.t).add(e.s);});
    const layerByNode=new Map(nodes.map(n=>[n,new Set()]));
    filteredEdges.forEach(e=>{layerByNode.get(e.s).add(e.layer);layerByNode.get(e.t).add(e.layer);});
    const labelByNode=new Map();

    const halos=document.createElementNS(ns,'g');
    halos.setAttribute('opacity','0.22');
    g.appendChild(halos);
    const nodesByTheme=new Map();
    nodes.forEach(name=>{const theme=nodeTheme.get(name)||'other';if(!nodesByTheme.has(theme))nodesByTheme.set(theme,[]);nodesByTheme.get(theme).push(name);});
    nodesByTheme.forEach((themeNodes,theme)=>{
        if(themeNodes.length<3)return;
        let cx=0,cy=0;
        themeNodes.forEach(name=>{const p=pos[idx.get(name)];cx+=p.x;cy+=p.y;});
        cx/=themeNodes.length;cy/=themeNodes.length;
        let maxDx=0,maxDy=0;
        themeNodes.forEach(name=>{const p=pos[idx.get(name)];maxDx=Math.max(maxDx,Math.abs(p.x-cx));maxDy=Math.max(maxDy,Math.abs(p.y-cy));});
        const halo=document.createElementNS(ns,'ellipse');
        halo.setAttribute('cx',cx);halo.setAttribute('cy',cy);
        halo.setAttribute('rx',Math.min(260,Math.max(48,maxDx+28)));
        halo.setAttribute('ry',Math.min(180,Math.max(34,maxDy+22)));
        halo.setAttribute('fill',colorForTheme(theme));
        halo.setAttribute('fill-opacity','0.12');
        halo.setAttribute('stroke',colorForTheme(theme));
        halo.setAttribute('stroke-opacity','0.18');
        halo.setAttribute('stroke-width','1.2');
        halos.appendChild(halo);
    });

    filteredEdges.forEach(e=>{
        const si=idx.get(e.s),ti=idx.get(e.t);
        const p1=pos[si],p2=pos[ti];
        const layerOffset=(layerRank(e.layer)-3)*6;
        const pairHash=(stableHash(e.s+'|'+e.t+'|'+e.layer)%9)-4;
        const themeOffset=(nodeTheme.get(e.s)===nodeTheme.get(e.t))?8:20;
        const bend=layerOffset+pairHash*3+themeOffset;
        const path=document.createElementNS(ns,'path');
        path.setAttribute('d',curvePath(p1,p2,bend));
        path.setAttribute('fill','none');
        path.setAttribute('stroke',layerColors[e.layer]||layerColors.other);
        path.setAttribute('stroke-width','1.35');
        path.setAttribute('stroke-opacity','0.24');
        path.dataset.s=e.s;path.dataset.t=e.t;
        path.setAttribute('class','edge');
        g.appendChild(path);
    });

    nodes.forEach((name,i)=>{
        const p=pos[i];
        const c=document.createElementNS(ns,'circle');
        c.setAttribute('cx',p.x);c.setAttribute('cy',p.y);c.setAttribute('r','4.1');
        c.setAttribute('fill',nodeColor.get(name));c.setAttribute('fill-opacity','0.95');
        c.dataset.n=name;c.dataset.theme=nodeTheme.get(name);c.style.cursor='pointer';
        const tt=document.createElementNS(ns,'title');tt.textContent=name;c.appendChild(tt);
        c.addEventListener('click',()=>{selectedNode=(selectedNode===name)?'':name;highlight();});
        g.appendChild(c);

        const t=document.createElementNS(ns,'text');
        t.setAttribute('x',p.x+7);t.setAttribute('y',p.y-5);t.setAttribute('font-size','10');
        t.setAttribute('fill','#17324d');t.setAttribute('opacity','0.88');
        t.dataset.n=name;t.textContent=showAllLabels?name:shortName(name,34);
        g.appendChild(t);
        labelByNode.set(name,t);
    });

    let scale=1,tx=0,ty=0,drag=false,sx=0,sy=0;
    if(query && focusNodes.length){
        const keptFocus=focusNodes.filter(n=>idx.has(n));
        if(keptFocus.length){
            let cx=0,cy=0;
            keptFocus.forEach(n=>{const p=pos[idx.get(n)];cx+=p.x;cy+=p.y;});
            cx/=keptFocus.length;cy/=keptFocus.length;
            scale=1.22;
            tx=(width/2)-cx*scale;
            ty=(height/2)-cy*scale;
            if(!selectedNode || !idx.has(selectedNode)){
                selectedNode=keptFocus[0];
            }
        }
    }

    function updateLabelVisibility(){
        const neighbors=selectedNode?adj.get(selectedNode):null;
        labelByNode.forEach((labelEl,name)=>{
            const i=idx.get(name);
            if(selectedNode){
                const near=name===selectedNode||(neighbors&&neighbors.has(name));
                setSvgVisible(labelEl,(near || scale>=2.1));
                return;
            }
            if(showAllLabels){
                labelEl.textContent=name;
                setSvgVisible(labelEl,true);
                return;
            }
            labelEl.textContent=shortName(name,34);
            if(scale>=2.0){setSvgVisible(labelEl,true);return;}
            if(scale>=1.55){setSvgVisible(labelEl,(i%3===0));return;}
            if(scale>=1.2){setSvgVisible(labelEl,(i%7===0));return;}
            setSvgVisible(labelEl,false);
        });
    }

    function highlight(){
        const neighbors=selectedNode?adj.get(selectedNode):null;
        g.querySelectorAll('.edge').forEach(l=>{
            if(!selectedNode){l.setAttribute('stroke-opacity','0.24');l.setAttribute('stroke-width','1.35');return;}
            const hit=l.dataset.s===selectedNode||l.dataset.t===selectedNode;
            l.setAttribute('stroke-opacity',hit?'0.92':'0.05');
            l.setAttribute('stroke-width',hit?'2.2':'1.0');
        });
        g.querySelectorAll('circle').forEach(c=>{
            const n=c.dataset.n;
            if(!selectedNode){
                c.setAttribute('r','4.1');
                c.setAttribute('fill',nodeColor.get(n));
                c.setAttribute('fill-opacity','0.95');
                return;
            }
            const hit=n===selectedNode||(neighbors&&neighbors.has(n));
            c.setAttribute('r',n===selectedNode?'6.2':(hit?'4.9':'2.4'));
            c.setAttribute('fill',n===selectedNode?'#be5d00':(hit?nodeColor.get(n):'#c7d4e2'));
            c.setAttribute('fill-opacity',hit?'1':'0.55');
        });
        updateLabelVisibility();
        if(!selectedNode){
            setInfo('Knoten anklicken, um Details zu sehen (Thema aus Mapping-Domäne, Grad, Layer, Nachbarn).');
            return;
        }
        const neigh=Array.from(neighbors||[]);
        const layers=Array.from(layerByNode.get(selectedNode)||[]).sort();
        const meta=metaFor(selectedNode);
        const neighborsHtml=neigh.length?neigh.map(n=>`<div class="neighbor-item">${escHtml(n)}</div>`).join(''):'<div class="neighbor-item">-</div>';
        setInfo(`<strong>${escHtml(selectedNode)}</strong><br><span class="muted">Thema (Domain):</span> ${escHtml(meta.theme)} &nbsp; <span class="muted">Grad:</span> ${neigh.length} &nbsp; <span class="muted">Layer:</span> ${escHtml(layers.join(', ')||'-')}<br><span class="muted">Domains:</span> ${escHtml(meta.domains||'-')}<br><span class="muted">Nachbarn:</span><div class="neighbor-list">${neighborsHtml}</div>`);
    }

    function apply(){
        g.setAttribute('transform',`translate(${tx} ${ty}) scale(${scale})`);
        updateLabelVisibility();
    }

    svg.onwheel=(ev)=>{ev.preventDefault();scale=Math.max(0.35,Math.min(3.6,scale*(ev.deltaY<0?1.08:0.92)));apply();};
    svg.onmousedown=(ev)=>{drag=true;sx=ev.clientX;sy=ev.clientY;};
    svg.onmouseup=()=>{drag=false;};
    svg.onmouseleave=()=>{drag=false;};
    svg.onmousemove=(ev)=>{if(!drag)return;tx+=ev.clientX-sx;ty+=ev.clientY-sy;sx=ev.clientX;sy=ev.clientY;apply();};
    apply();
    highlight();
}
buildThemeColorMap();
window.addEventListener('DOMContentLoaded',drawGraph);

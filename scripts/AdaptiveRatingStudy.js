
const clamp=x=>Math.max(2,Math.min(7,x));
const expected=(a,b,d)=>1/(1+10**((b-a)/d));
function rng(s){return ()=>((s=(Math.imul(s,1664525)+1013904223)>>>0)/4294967296);}
const pair=(a,b)=>a<b?a+":"+b:b+":"+a;
const mean=x=>x.reduce((a,b)=>a+b,0)/x.length;
function run(n,courts,seed,kind,variant,scale,d,async){
  const gen=rng(seed*11213+17), outcome=rng(seed*2273+67), shuffle=rng(seed*911+123);
  const truth=Array.from({length:n},()=>2.3+3.9*gen());
  if(kind===6||kind===7)truth.fill(kind===6?5:3,1),truth[0]=kind===6?2.4:6.2;
  if(kind===12)truth.forEach((_,i)=>truth[i]=i%2?6.95:2.05);
  if(kind===13)truth.forEach((_,i)=>truth[i]=3.8+i%4*.04);
  const nr=truth.map((_,i)=>kind===8||kind===9&&i%3===0||(kind===10||kind===11)&&i===0);
  if(kind===10||kind===11)truth[0]=kind===10?6.4:2.2;
  const known=truth.map((r,i)=>nr[i]?null:clamp(r+((kind===1&&i===0||kind===3&&i%3===0)?2:
    (kind===2&&i===0||kind===4&&i%3===0)?-2:0)));
  const estimate=[...known], first=known.map(x=>x??4), count=truth.map(()=>0);
  const q=truth.map((_,i)=>i), occupied=Array(courts).fill(null), partners=new Map(), opponents=new Map();
  const sum={games:0,spread:0,trueGap:0,estimatedGap:0,delta:0,partners:0,opponents:0,util:0,waiting:0,clamps:0};
  const errors=new Map(), relative=new Map();
  function check(label){
    const values=estimate.map((x,i)=>(x??4)-truth[i]), center=mean(values);
    return {absolute:Math.abs(values[label]),relative:Math.abs(values[label]-center)};
  }
  function fill(){
    const free=occupied.map((p,i)=>p?null:i).filter(i=>i!==null);
    const size=4*Math.min(free.length,Math.floor(q.length/4));
    const admitted=q.splice(0,size);
    if(variant==="adaptive"){
      const refs=estimate.filter((value,i)=>value!==null&&(!nr[i]||count[i]>=3)).sort((a,b)=>a-b);
      const median=refs.length?(refs[(refs.length-1)>>1]+refs[refs.length>>1])/2:4;
      for(const player of admitted) if(estimate[player]===null) first[player]=estimate[player]=median;
      admitted.sort((a,b)=>estimate[a]-estimate[b]);
    }
    for(let i=0;i<admitted.length;i+=4){
      const [a,b,c,e]=admitted.slice(i,i+4), choices=[[a,b,c,e],[a,c,b,e],[a,e,b,c]];
      const avg=(a,b)=>(estimate[a]+estimate[b])/2;
      const gap=([a,b,c,d])=>Math.abs(avg(a,b)-avg(c,d));
      const p=([a,b,c,d])=>(partners.get(pair(a,b))??0)+(partners.get(pair(c,d))??0);
      const o=([a,b,c,d])=>[pair(a,c),pair(a,d),pair(b,c),pair(b,d)].reduce((s,x)=>s+(opponents.get(x)??0),0);
      const best=Math.min(...choices.map(gap));
      occupied[free[i/4]]=variant==="adaptive"?choices.filter(x=>gap(x)<=best+.1000000001).sort((x,y)=>p(x)-p(y)||o(x)-o(y)||gap(x)-gap(y))[0]:choices[0];
    }
    const ids=[...q,...occupied.flatMap(x=>x??[])];
    if(ids.length!==n||new Set(ids).size!==n) throw Error("conservation");
  }
  fill();
  for(let tick=0;tick<32;tick++){
    const ready=occupied.map((p,i)=>p?i:null).filter(i=>i!==null);
    const finished=async?[ready[Math.floor(outcome()*ready.length)]]:ready;
    sum.util+=ready.length/courts;
    sum.waiting+=q.length;
    for(const court of finished){
      const [a,b,c,dPlayer]=occupied[court], group=occupied[court];
      const gap=(v)=>(v[a]+v[b]-v[c]-v[dPlayer])/2;
      const chance=expected(gap(truth),0,d), prediction=expected(gap(estimate.map(x=>x??4)),0,1.5);
      const w=+(outcome()<chance);
      sum.games++;sum.spread+=Math.max(...group.map(i=>truth[i]))-Math.min(...group.map(i=>truth[i]));
      sum.trueGap+=Math.abs(gap(truth));sum.estimatedGap+=Math.abs(gap(estimate.map(x=>x??4)));
      for(const [history, keys, metric] of [[partners,[pair(a,b),pair(c,dPlayer)],"partners"],[opponents,[pair(a,c),pair(a,dPlayer),pair(b,c),pair(b,dPlayer)],"opponents"]])
        for(const key of keys){sum[metric]+=+(history.has(key));history.set(key,(history.get(key)??0)+1);}
      for(const i of group){
        if(variant==="adaptive"){
          const old=estimate[i], k=(count[i]<3&&nr[i]?1.25:count[i]<5?1:count[i]<10?.65:.45)*scale;
          estimate[i]=clamp(old+k*(i===a||i===b?w-prediction:prediction-w));
          sum.delta+=Math.abs(old-estimate[i]);sum.clamps+=+(estimate[i]===2||estimate[i]===7);
        }
        count[i]++;
      }
      if(variant==="adaptive") for(const i of group) if([1,3,5,10].includes(count[i])){
        const e=check(i), level=count[i];
        errors.set(level,[...(errors.get(level)??[]),e.absolute]);
        relative.set(level,[...(relative.get(level)??[]),e.relative]);
      }
      if(variant!=="fifo")for(let i=3;i>0;i--){const j=Math.floor(shuffle()*(i+1));[group[i],group[j]]=[group[j],group[i]];}
      q.push(...group);occupied[court]=null;
    }
    fill();
  }
  const bias=estimate.map((r,i)=>(r??4)-truth[i]);
  return {...Object.fromEntries(Object.entries(sum).map(([k,v])=>[k,["games"].includes(k)?v:v/(["util","waiting"].includes(k)?32:sum.games)])),
    absolute:mean(bias.map(Math.abs)),relative:mean(bias.map(x=>Math.abs(x-mean(bias)))),bias:mean(bias),
    initial:mean(first.map((r,i)=>Math.abs(r-truth[i]))),min:Math.min(...count),max:Math.max(...count),errors,relativeByGame:relative};
}
function study(){
  const output=[];
  for(const d of [1,1.5,2.25])for(const [variant,scale] of [["fifo",0],["random",0],["adaptive",1],["adaptive",.75],["adaptive",.6],["adaptive",.5]]){
    const rows=[];
    for(const n of [4,5,8,10,12,17,20,40])for(let kind=0;kind<14;kind++)for(let seed=1;seed<=8;seed++){
      const courts=seed%2?1:Math.max(1,Math.floor(n/6));
      rows.push(run(n,courts,seed,kind,variant,scale,d,seed%3===0));
    }
    const fmt=x=>+x.toFixed(3), fields=["initial","absolute","relative","bias","spread","trueGap","estimatedGap","delta","clamps","partners","opponents","waiting","util","min","max"];
    const metrics=Object.fromEntries(fields.map(key=>[key,fmt(mean(rows.map(x=>x[key])))]));
    for(const [name,field] of [["errorByGame","errors"],["relativeByGame","relativeByGame"]]){
      metrics[name]=Object.fromEntries([1,3,5,10].map(level=>[level,variant==="adaptive"?fmt(mean(rows.flatMap(r=>r[field].get(level)??[]))):null]));
    }
    output.push({d,variant,scale,scenarios:rows.length,games:rows.reduce((s,r)=>s+r.games,0),...metrics});
  }
  return output;
}

console.log(JSON.stringify(study(), null, 2));
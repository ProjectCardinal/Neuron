// Run with node tools/landscape.mjs. No runtime image generation or external art.
import { writeFileSync } from 'node:fs'
import { deflateSync, crc32 } from 'node:zlib'

const W=640, H=360
const pixels=new Uint32Array(W*H)
const word=n=>{const b=Buffer.alloc(4); b.writeUInt32BE(n); return b}
function png(name) {
  const chunk=(type,data)=>{
    const body=Buffer.concat([Buffer.from(type),data])
    return Buffer.concat([word(data.length),body,word(crc32(body))])
  }
  const data=Buffer.alloc((W*3+1)*H)
  for(let i=0;i<pixels.length;i++) data.writeUIntBE(pixels[i],1+Math.floor(i/W)+3*i,3)
  const path=new URL('../src/main/resources/assets/neuron/textures/gui/'+name+'.png',import.meta.url)
  writeFileSync(path,Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),
    chunk('IHDR',Buffer.concat([word(W),word(H),Buffer.from([8,2,0,0,0])])),
    chunk('IDAT',deflateSync(data,{level:9})),chunk('IEND',Buffer.alloc(0))]))
}

let seed
const rand=()=>((seed=(Math.imul(seed,1664525)+1013904223)>>>0)/4294967296)
const pick=n=>Math.floor(rand()*n)
const {min,max,round,abs,sin,cos,sqrt,floor}=Math
function blend(a,b,t) {
  t=max(0,min(1,t))
  const part=n=>round(((a>>n)&255)*(1-t)+((b>>n)&255)*t)<<n
  return part(16)|part(8)|part(0)
}
function dot(x,y,c) {
  x=round(x); y=round(y)
  if(x>=0 && x<W && y>=0 && y<H) pixels[x+W*y]=c
}
function rect(x,y,w,h,c) {
  for(let j=max(0,round(y));j<min(H,round(y+h));j++)
    pixels.fill(c,j*W+max(0,min(W,round(x))),j*W+max(0,min(W,round(x+w))))
}
function line(x,y,X,Y,c) {
  const count=max(1,abs(X-x),abs(Y-y))
  for(let i=0;i<=count;i++) dot(x+(X-x)*i/count,y+(Y-y)*i/count,c)
}
function disk(x,y,r,c) {
  for(let i=-r;i<=r;i++) {
    const w=round(sqrt(r*r-i*i))
    rect(x-w,y+i,2*w+1,1,c)
  }
}
function noise(n,amp) {
  const values=Array.from({length:Math.ceil(W/n)+2},()=>rand()-.5)
  return x=>amp*(values[floor(x/n)]*(1-x%n/n)+values[floor(x/n)+1]*(x%n/n))
}
function contour(points,amp) {
  const octave=[noise(12,amp),noise(4,amp*.53),noise(1,amp*.29)]
  return Array.from({length:W},(_,x)=>{
    const i=points.findIndex(p=>p[0]>x)
    const [a,b]=points[i-1], [c,d]=points[i]
    return round(b+(d-b)*(x-a)/(c-a)+octave.reduce((v,n)=>v+n(x),0))
  })
}
// The order is zenith, sky, horizon, sun, far ridge, middle, cliff, shadow, ink and banner.
const palettes={
  neuron:'0b1738 2874aa ffc99b fff7d8 80769a 415a89 17355b 10233c 090f21 ff6545',
  neon_green:'031a24 0e665f bde9a0 fffad8 4eada0 257977 164c52 0a343f 06151d e4fc57',
  sunset:'411b56 bd4757 ffbd69 fff2ab c85565 953960 542451 351a40 1c102c ff963b',
  orchid:'1b1748 8155b5 fda5bd fff2e0 b75b9a 624184 38275d 23194a 140f2c ff6797',
  monochrome:'08090c 464952 c7c7c7 f9fafc 85868e 5d6069 34363d 21232a 0e1014 f4f5f6'
}
function illustrate(name,palette,index) {
  seed=77+index*308
  const [night,sky,haze,sun,far,mid,stone,dark,ink,flag]=palette.split(' ').map(v=>parseInt(v,16))
  const mono=index===4, green=index===1, violet=index===3
  const sx=439,sy=133
  for(let y=0;y<H;y++) for(let x=0;x<W;x++) {
    const t=(y+((x+2*(y%2))%4)*.8)/235
    const color=t<.52?blend(night,sky,t/.52):blend(sky,haze,(t-.52)/.48)
    const r=Math.hypot(x-sx,y-sy)
    dot(x,y,blend(color,haze,max(0,1-r/182)**2*.67))
  }
  for(let i=0;i<220;i++) {
    const x=pick(W),y=pick(127)
    const color=blend(pixels[x+y*W],sun,.18+rand()*.53)
    dot(x,y,color)
    if(i%24===0){rect(x-1,y,3,1,color);rect(x,y-2,1,5,color)}
  }
  const radius=index===2?63:49
  disk(sx,sy,radius,sun)
  if(mono || violet) disk(sx-14,sy-10,radius-5,blend(night,sky,.45))
  if(violet) for(let i=0;i<1000;i++){
    const a=i*.006283
    if(sin(a)<0 && abs(cos(a))<.55) continue
    dot(sx+89*cos(a),sy+15*sin(a)-29*cos(a),sun)
  }
  // Wind-sheared cloud banks with lit lower edges.
  for(let i=0;i<46;i++) {
    const x=pick(W),y=40+pick(145),w=14+pick(93)
    if(abs(sx-x)<55 && y<143) continue
    const color=blend(pixels[x+y*W],haze,.24+rand()*.28)
    for(let j=0;j<17;j++){
      const dx=rand()-.5
      const v=round((1-abs(dx)*2)*rand()*w/10)
      rect(x+dx*w,y-v,3+pick(w*.38),v+1,color)
    }
    rect(x-w*.55,y+1,w+8,1,blend(color,sun,.38))
    rect(x-w*.1,y+4,w*.75,1,color)
  }
  const distant=contour([[0,155],[118,88],[168,168],[218,146],[251,185],[327,112],[395,181],[426,162],[481,194],[557,126],[579,140],[617,82],[640,112]],13)
  for(let x=0;x<W;x++){
    const y=distant[x]
    const face=distant[max(0,x-13)]-y
    const light=face*(x<sx?-1:1)>0
    rect(x,y,1,275-y,blend(far,haze,light?.44:.17))
    if(light || rand()<.17) rect(x,y,1,max(0,154-y)*rand()*.48,blend(haze,sun,.37))
    for(let j=0;j<4;j++) {
      const k=pick(60)
      line(x,y+k,x+(x<sx?-1:1)*pick(9),y+k+pick(16),blend(far,haze,.1+rand()*.32))
    }
  }
  const ridge=contour([[0,117],[133,168],[200,144],[287,210],[344,172],[421,226],[540,189],[604,122],[640,148]],14)
  for(let x=0;x<W;x++){
    rect(x,ridge[x],1,275-ridge[x],mid)
    if(x%2===0) rect(x,ridge[x]-pick(7),1,8,mid)
    for(let j=0;j<3;j++) rect(x,ridge[x]+pick(30),1,pick(30),blend(mid,far,.18))
  }
  for(let i=0;i<65;i++){
    const x=pick(W),y=183+pick(56)
    rect(x,y,pick(90)+4,1+pick(3),blend(mid,haze,.51))
  }
  const lit=blend(stone,haze,.40)
  function tower(x,y,w,h,peak,banner=false) {
    const t=y-h, a=x-floor(w/2)
    rect(a,t,w,h,stone)
    rect(a,t,w*.35,h,lit)
    rect(a+w-2,t,2,h,dark)
    rect(a-1,t+3,w+2,2,dark)
    rect(a-1,t,w+2,1,lit)
    for(let j=t+7;j<y-1;j+=7)
      for(let i=a+2;i<a+w-1;i+=4) rect(i,j,1,3,rand()<.4?sun:dark)
    for(let i=0;i<peak;i++){
      const r=floor((w/2+2)*((peak-i)/peak)**1.4)
      rect(x-r,t-i-1,2*r+1,1,dark)
      rect(x-r,t-i-1,max(1,r*.67),1,mid)
    }
    rect(x,t-peak-5,1,7,dark)
    if(banner){
      rect(x,t-peak-12,1,12,dark)
      for(let i=0;i<17;i++) rect(x+1+i,t-peak-12+round(1.5*sin(i*.35)),1,6-floor(i/3),flag)
    }
  }
  function pine(x,y,h,color) {
    const r=h*.18
    rect(x-1,y-h,2,h,color)
    for(let i=1;i<h*.92;i++) {
      const w=r*(i/h)*(.46+.4*((i%max(4,round(h/6)))/max(4,round(h/6)))+rand()*.47)
      rect(x-w,y-h+i,w*2+1,1,color)
      if(rand()<.33) rect(x+w,y-h+i,1,2,color)
    }
  }
  // Aqueduct across the valley. Each pier sits in the lake.
  for(let x=215;x<635;x++){
    const dx=(x-215)%37-18
    const edge=abs(dx)>15
    rect(x,196,1,edge?58:round(24-sqrt(225-dx*dx)),stone)
    if(edge && dx>15)rect(x,203,1,51,lit)
    dot(x,195,lit)
    if(x%6===0) rect(x,192,2,4,stone)
  }
  for(const x of [326,363,548,585]) tower(x,196,9,13,9)
  if(index===2){
    for(const [x,y,h] of [[425,190,25],[469,185,55],[503,185,31]]){
      tower(x,y,14,h,10)
      for(let j=0;j<4;j++){
        let a=.45+j*1.571
        for(let k=2;k<h*.63;k++){
          const px=x+cos(a)*k,py=y-h+sin(a)*k
          rect(px,py,k<h*.25?1:4,2,dark)
        }
      }
    }
  } else if(violet){
    // Hilltop observatory and its copper telescope.
    for(const [x,y,r] of [[414,169,11],[501,166,15],[458,135,30]]) {
      rect(x-r,y,2*r,191-y,stone)
      rect(x-r,y,r*.4,188-y,mid)
      for(let j=-r;j<=r;j++){
        const h=round(sqrt(r*r-j*j))
        rect(x+j,y-h,1,h,j<-r*.45?lit:j<0?mid:dark)
        dot(x+j,y-h,j<0?sun:flag)
        if(j%6===0)rect(x+j,y+6,2,round(r*.5),sun)
      }
      rect(x-r-3,y,2*r+6,4,dark)
      rect(x-r-2,y,2*r+4,1,flag)
      rect(x-r-1,y+r*.72,2*r+2,3,dark)
    }
    for(let i=0;i<=50;i++){
      const x=464+i,y=121-i*.67,h=i<40?11:17
      rect(x,y-h/2,2,h,dark)
      rect(x,y-h/2,2,2,i>47?flag:mid)
    }
    for(let i=0;i<15;i++)pine(383+pick(150),196,8+pick(24),dark)
  } else if(mono){
    // A ruined nave. The sky shows through each lancet window.
    for(let i=0;i<95;i++){
      const x=410+i,d=abs(47-i),y=round(91+d*.92)+pick(4)
      const arch=abs(i%19-9)
      const depth=9+abs(i%19-9)*1.35
      rect(x,y,1,arch>6?190-y:depth,stone)
      rect(x,y,1,4,dark)
      if(arch===7)rect(x,y+19,1,165-y,lit)
    }
    rect(411,158,93,30,dark)
    for(const x of [413,499]){
      rect(x-10,105,21,83,stone)
      rect(x-10,105,4,80,mid)
      for(let i=0;i<6;i++)rect(x-11+i*4,99+pick(4),3,7,stone)
      for(let j=-6;j<8;j+=5)rect(x+j,117,2,16,dark)
      rect(x-12,107,25,3,dark)
    }
    for(let i=0;i<11;i++)pine(399+pick(115),197,12+pick(20),dark)
  } else if(green){
    for(let i=0;i<4;i++){
      const w=60-i*9,t=173-i*17
      rect(464-w*.36,t,w*.72,17,stone)
      for(let j=-w/2;j<w/2;j++) rect(464+j,t-9+6*sin(Math.PI*abs(j)/w),1,6,dark)
      for(let j=-w*.25;j<w*.25;j+=4) rect(464+j,t+4,2,6,sun)
    }
    tower(464,120,10,6,17,true)
    for(let i=0;i<22;i++) pine(390+pick(137),198,19+pick(34),stone)
  } else {
    for(let i=0;i<24;i++) tower(406+pick(108),187,6+pick(9),6+pick(27),5+pick(9))
    tower(459,180,25,53,19)
    tower(441,177,12,58,24)
    tower(462,150,13,57,32,true)
    tower(479,176,11,42,18,true)
    tower(492,182,13,35,11)
    tower(422,181,9,39,14,true)
    tower(453,184,20,25,13)
    tower(509,190,8,30,9)
    rect(411,177,97,14,dark)
    for(let j=0;j<100;j+=6)rect(411+j,174,4,4,dark)
    tower(430,191,12,28,8)
    tower(483,188,11,27,11)
  }
  const cliff=contour([[0,300],[341,269],[382,237],[406,190],[430,184],[504,182],[527,210],[540,247],[640,270]],8)
  for(let x=359;x<570;x++){
    const y=cliff[x]
    rect(x,y,1,260-y,stone)
    rect(x,y,1,4+rand()*16,dark)
    if(x%9<3 || x%21===2)rect(x,y+7,1,6+rand()*43,mid)
    if(x%4===0)rect(x,y-3,3,4,dark)
  }
  for(const x of [412,415,417,494,495,498,502]){
    const y=cliff[x]+2
    rect(x,y,2,252-y,blend(haze,sky,.68))
    rect(x,y,1,pick(54)+7,blend(sun,sky,.35))
  }
  for(let i=0;i<42;i++) {
    const x=389+pick(136)
    if(x>408&&x<427 || x>489&&x<504) continue
    pine(x,cliff[x]+3,pick(16)+4,dark)
  }
  for(let i=0;i<11;i++) {
    const x=327+pick(67),y=89+pick(43)
    line(x-3,y-1,x,y+1,stone);line(x,y+1,x+3,y-2,stone)
  }
  // Broken reflections fade into still water.
  for(let y=248;y<H;y++){
    const shift=pick(12)-6
    for(let x=0;x<W;x++){
      const sample=pixels[(495-y)*W+min(639,max(0,x+shift+pick(4)))]
      dot(x,y,blend(sample,sky,.26+(y-248)*.004))
    }
    for(let j=0;j<18;j++){
      const x=pick(W)
      rect(x,y,2+pick(20),1,blend(pixels[y*W+x],haze,rand()*.28))
    }
    if(rand()<.67)rect(430+pick(60)-30,y,2+pick(26),1,blend(haze,sun,rand()))
  }
  const hill=contour([[0,111],[75,175],[111,161],[190,211],[245,216],[297,252],[384,273],[448,321],[530,280],[598,237],[640,196]],10)
  for(let x=0;x<W;x++){
    rect(x,hill[x],1,H,dark)
    if(x%4===0)pine(x,hill[x]+3,6+pick(35),dark)
  }
  const edge=contour([[0,260],[125,208],[232,272],[295,261],[358,322],[466,337],[584,286],[640,292]],8)
  for(let x=0;x<W;x++){
    rect(x,edge[x],1,H,ink)
    for(let i=0;i<3;i++)rect(x,edge[x]-pick(6),2,6,ink)
    if(x%3===0 && rand()<.58) rect(x,edge[x]+pick(30),pick(4)+1,1,rand()<.21?flag:stone)
  }
  for(const [x,h] of [[31,237],[58,160],[107,206],[147,144],[185,108],[285,127],[308,68],[336,49],[547,40],[593,101],[638,165]])pine(x,edge[x]+10,h,ink)
  for(let i=0;i<140;i++){
    const x=pick(W)
    if((x<300 || x>570) && rand()<.55)pine(x,edge[x]+8,pick(81)+7,ink)
  }
  if(mono)for(let i=0;i<pixels.length;i++){
    const v=(pixels[i]>>8)&255
    pixels[i]=v*65793
  }
}
Object.entries(palettes).forEach(([name,colors],index)=>{illustrate(name,colors,index);png(name)})

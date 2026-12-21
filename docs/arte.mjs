// Pixel art original. Execute da raiz de BigBangFishing, com Node 24.
import {writeFileSync,mkdirSync} from 'node:fs';
import {deflateSync,crc32} from 'node:zlib';
const root='../BigMinecraftAddons/src/client/resources/assets/bigminecraftaddons/textures/item/fishing/';
mkdirSync(root,{recursive:true});
const hex=n=>Buffer.from(n+'ff','hex');
const int=n=>{let b=Buffer.alloc(4);b.writeUInt32BE(n);return b};
function chunk(name,data){
 const bytes=Buffer.concat([Buffer.from(name),data]);
 return Buffer.concat([int(data.length),bytes,int(crc32(bytes))]);
}
function png(path,w,h,at){
 let raw=Buffer.alloc((w*4+1)*h);
 for(let y=0;y<h;y++)for(let x=0;x<w;x++){
  let c=at(x,y);if(c)hex(c).copy(raw,(w*4+1)*y+1+4*x);
 }
 writeFileSync(path,Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',Buffer.concat([int(w),int(h),Buffer.from([8,6,0,0,0])])),chunk('IDAT',deflateSync(raw)),chunk('IEND',Buffer.alloc(0))]));
}
const ink='211828',wood='62342c',warm='a45936',gold='ffce77',copper='e5793e',dark='8f3927',sea='159d9e',mint='62fff0',light='dbfff0';
function rod(cast){
 const grid=Array.from({length:32},()=>Array(32).fill(null));
 const put=(x,y,c)=>grid[y][x]=c;
 const stamp=(x,y,rows)=>rows.forEach((row,j)=>[...row].forEach((k,i)=>{if(k!='.')put(x+i,y+j,({x:ink,w:wood,c:copper,g:gold,d:dark,t:sea,m:mint,l:light})[k])}));
 if(!cast){
  for(let i=0;i<17;i++){let x=15+Math.floor(i*.83);put(x,19-i,sea);put(x+1,19-i,mint)}
  for(let y=4;y<18;y++){put(29,y,sea);put(28,y,mint)}
  stamp(25,15,['...x...','..xcx..','.xgggx.','..xlx..','..xcx..','.xlllx.','.xcccx.','..xxx..','...x.x.','...xx..']);
 }
 for(let i=0;i<27;i++){
  const x=i+2,y=29-i-(i>17?Math.floor((i-17)/3):0);
  const band=[1,2,8,9,13,18,23,26].includes(i), wrap=[4,6,15,20].includes(i);
  const colors=band?[ink,gold,copper,dark,ink]:wrap?[ink,mint,sea,wood,ink]:[ink,warm,wood,wood,ink];
  if(i>=16)colors.splice(3,1);
  if(i>=22)colors.splice(2,1);
  for(let j=0;j<colors.length;j++)if(y+j-2>=0)put(x,y+j-2,colors[j]);
 }
 stamp(26,0,['.xxx','xggx','xctx','.xx.']);
 stamp(1,27,['.xx..','xgcx.','xgcdx','.xdx.','..x..']);
 stamp(9,18,['...xxxx....','..xgggcx...','.xgcddccx..','xgdxmmxgx..','xgxmltmxgx.','xgxtmgmxgx.','xcxxttxgcx.','.xggccggx..','..xdddxxcx.','...xxxx.xgx','.........x.']);
 return grid;
}
const pair=[rod(false),rod(true)];
pair.forEach((g,i)=>png(root+'porto'+(i?'_cast':'')+'.png',32,32,(x,y)=>g[y][x]));
png('docs/vara.png',840,424,(x,y)=>{
 const i=+(x>=420),a=Math.floor((x%420-18)/12),b=Math.floor((y-20)/12);
 return pair[i][b]?.[a]??(i?'b0d8da':'304355');
});

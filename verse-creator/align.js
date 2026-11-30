// Normalize only a comparison copy. Display and export always use original pack rows.
export function tokens(text) {
  return text.normalize("NFKD").replace(/[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]/g,"")
    .replace(/[ٱأإآ]/g,"ا").replace(/ى/g,"ي").replace(/ة/g,"ه")
    .replace(/[^\u0621-\u063a\u0641-\u064a]+/g," ").trim().split(/\s+/).filter(Boolean);
}
function alike(a,b) {
  if(a===b) return 3;
  if(Math.min(a.length,b.length)<4) return -2;
  const shorter=a.length<=b.length?a:b, longer=a.length>b.length?a:b;
  if(longer.length-shorter.length>1) return -2;
  let i=0,j=0,errors=0;
  while(i<shorter.length && j<longer.length) {
    if(shorter[i]===longer[j]) {i++;j++;continue;}
    if(++errors>1) return -2;
    if(shorter.length===longer.length) i++;
    j++;
  }
  return errors+(longer.length-j)<=1 ? 1 : -2;
}
export function align(segments,verses) {
  const ref=verses.flatMap(([number,text])=>tokens(text).map(word=>({number,word})));
  const output=[];
  let cursor=-1;
  for(const [start,end,text] of segments) {
    const heard=tokens(text);
    if(!heard.length || !ref.length || end<=start) continue;
    let prev=new Int16Array(ref.length+1);
    const directions=[];
    let best=0, bestI=0,bestJ=0, preference=Infinity;
    for(let i=1;i<=heard.length;i++) {
      const next=new Int16Array(ref.length+1), dir=new Uint8Array(ref.length+1);
      for(let j=1;j<=ref.length;j++) {
        const match=prev[j-1]+alike(heard[i-1],ref[j-1].word);
        const score=Math.max(0,match,prev[j]-2,next[j-1]-2);
        next[j]=score;
        if(score) dir[j]=score===match?1:score===prev[j]-2?2:3;
        const distance=Math.abs(j-i-(cursor+1));
        if(score>best || (score===best && distance<preference)) {
          best=score;bestI=i;bestJ=j;preference=distance;
        }
      }
      directions.push(dir);prev=next;
    }
    const matches=[];
    for(let i=bestI,j=bestJ;i>0 && j>0;) {
      const direction=directions[i-1][j];
      if(!direction) break;
      if(direction===1) {
        if(alike(heard[i-1],ref[j-1].word)>0) matches.push([i-1,j-1]);
        i--;j--;
      } else if(direction===2) i--; else j--;
    }
    matches.reverse();
    if(matches.length<2 || best/(3*heard.length)<0.50) continue;
    cursor=matches[matches.length-1][1];
    let groups=[];
    for(const [i,j] of matches) {
      const number=ref[j].number;
      if(!groups.length || groups[groups.length-1].number!==number) groups.push({number,index:i});
    }
    for(let k=0;k<groups.length;k++) {
      const group=groups[k],a=k===0?start:Math.round(start+(end-start)*group.index/heard.length);
      const b=k+1===groups.length?end:Math.round(start+(end-start)*groups[k+1].index/heard.length);
      const last=output[output.length-1];
      if(last && last.number===group.number && a-last.end<750 && a>=last.start) last.end=b;
      else output.push({number:group.number,start:a,end:b});
    }
  }
  return output;
}

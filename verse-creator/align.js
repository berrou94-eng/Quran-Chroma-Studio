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
// Compare complete short readings without imposing the recognizer's word boundaries.
function nearVerse(words, candidates) {
  const phrase=words.join("");
  if(phrase.length<8 || phrase.length>96) return null;
  let best=0, runner=0, id=null;
  for(const [key,text] of candidates) {
    const target=tokens(text).join("");
    const length=Math.max(phrase.length,target.length);
    if(Math.abs(phrase.length-target.length)>length*.27) continue;
    let prev=Array.from({length:target.length+1},(_,i)=>i);
    for(let i=1;i<=phrase.length;i++) {
      const row=[i];
      for(let j=1;j<=target.length;j++) row.push(Math.min(row[j-1]+1,prev[j]+1,
        prev[j-1]+Number(phrase[i-1]!==target[j-1])));
      prev=row;
    }
    const score=1-prev[target.length]/length;
    if(score>best) {runner=best;best=score;id=key;} else runner=Math.max(runner,score);
  }
  return best>=.79 && best-runner>=.12 ? id : null;
}
export function align(segments,verses) {
  const ref=verses.flatMap(([number,text])=>tokens(text).map(word=>({number,word})));
  const output=[];
  let cursor=-1;
  for(const [start,end,text,spans] of segments) {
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
    if(matches.length<2 || best/(3*heard.length)<0.50) {
      const number=nearVerse(heard,verses);
      if(number!==null) output.push({number,start,end});
      continue;
    }
    const groups=[];
    for(const [i,j] of matches) {
      const number=ref[j].number;
      const current=groups[groups.length-1];
      if(current?.number===number) current.last=i;
      else groups.push({number,first:i,last:i});
    }
    const raw=text.trim().split(/\s+/);
    const times=raw.length===spans?.length
      ? raw.flatMap((word,i)=>tokens(word).map(()=>spans[i])) : [];
    const valid=times.length===heard.length && times.every(([a,b],i)=>
      Number.isFinite(a) && Number.isFinite(b) && a>=start && b>=a && b<=end &&
      (!i || a>=times[i-1][1]));
    // A phrase spanning two verses needs an observed boundary between them.
    if(groups.length>1 && (!valid || groups.some(g=>times[g.last][1]<=times[g.first][0]))) continue;
    cursor=matches[matches.length-1][1];
    for(const group of groups) {
      const timed=valid && times[group.last][1]>times[group.first][0];
      const a=timed?times[group.first][0]:start;
      const b=timed?times[group.last][1]:end;
      const last=output[output.length-1];
      if(last && last.number===group.number && a-last.end<750 && a>=last.start) last.end=b;
      else output.push({number:group.number,start:a,end:b});
    }
  }
  return output;
}

// Distinctive word pairs vote for a surah. Shared openings alone cannot decide a tie.
export function detectChapter(segments,verseIndex) {
  const heard=tokens(segments.map(row=>row[2]).join(" "));
  const wanted=new Map();
  for(let i=1;i<heard.length;i++) wanted.set(heard[i-1]+" "+heard[i],new Set());
  for(let i=2;i<heard.length;i++) wanted.set(heard.slice(i-2,i+1).join(" "),new Set());
  const candidates=[];
  const shortPassage=heard.join("").length<=96;
  for(const [reference,rows] of verseIndex) {
    const chapter=Number(reference.split("/")[0]);
    const text=rows.filter(r=>r.type==="word").map(r=>r.word).join(" ");
    if(shortPassage) candidates.push([chapter,text]);
    const words=tokens(text);
    for(let i=1;i<words.length;i++) {
      wanted.get(words[i-1]+" "+words[i])?.add(chapter);
      if(i>=2) wanted.get(words.slice(i-2,i+1).join(" "))?.add(chapter);
    }
  }
  const votes=new Map();
  for(const [phrase,chapters] of wanted) for(const chapter of chapters)
    votes.set(chapter,(votes.get(chapter)||0)+(phrase.split(" ").length-1)/chapters.size);
  const ranked=[...votes].sort((a,b)=>b[1]-a[1]);
  if(!ranked.length) return nearVerse(heard,candidates);
  const best=ranked[0],second=ranked[1]?.[1]||0;
  return best[1]>=1.35 && best[1]-second>=0.75 && best[1]>=second*1.3 ? best[0] : nearVerse(heard,candidates);
}

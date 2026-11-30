// Query the Unicode cmap before allowing an imported TrueType font to render verse glyphs.
export function coverage(buffer) {
  const d=new DataView(buffer),u16=i=>d.getUint16(i),u32=i=>d.getUint32(i);
  let cmap=0;
  for(let i=0;i<u16(4);i++) {
    const t=12+i*16;
    if(u32(t)===0x636d6170) cmap=u32(t+8);
  }
  if(!cmap) throw Error("الخط لا يتضمن جدول محارف Unicode");
  const checks=[];
  for(let i=0;i<u16(cmap+2);i++) {
    const rec=cmap+4+8*i,platform=u16(rec),encoding=u16(rec+2);
    if(platform!==0 && !(platform===3 && (encoding===1 || encoding===10))) continue;
    const t=cmap+u32(rec+4),format=u16(t);
    if(format===12) checks.push(cp=>{
      let lo=0,hi=u32(t+12)-1;
      while(lo<=hi) {
        const mid=(lo+hi)>>>1,g=t+16+mid*12,a=u32(g),b=u32(g+4);
        if(cp<a) hi=mid-1;else if(cp>b) lo=mid+1;else return u32(g+8)+cp-a>0;
      }return false;
    });
    if(format===4) checks.push(cp=>{
      const n=u16(t+6)/2, ends=t+14,starts=ends+2*n+2,deltas=starts+2*n,ranges=deltas+2*n;
      for(let j=0;j<n;j++) {
        if(cp>u16(ends+j*2)) continue;
        const first=u16(starts+j*2);if(cp<first) return false;
        const delta=u16(deltas+j*2),r=ranges+j*2,offset=u16(r);
        if(!offset) return ((cp+delta)&65535)!==0;
        const glyph=u16(r+offset+2*(cp-first));return glyph!==0 && ((glyph+delta)&65535)!==0;
      }return false;
    });
  }
  if(!checks.length) throw Error("جدول الخط غير مدعوم");
  return text=>Array.from(new Set(text)).every(c=>/\s/.test(c)||checks.some(check=>check(c.codePointAt(0))));
}

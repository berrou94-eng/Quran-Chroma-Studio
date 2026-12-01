import {align,detectChapter} from "./align.js";
const el=id=>document.getElementById(id);
export function startCaptions(verseIndex,render) {
  const api=window.SpeechCaptions;
  if(!api) return;
  const panel=el("auto-panel"), start=el("auto-start"), info=el("auto-info"),review=el("auto-review"),apply=el("auto-apply");
  panel.hidden=false;
  let transcript=[], busy=false;
  start.textContent=api.hasModel()?"تحليل صوت المشروع":"تنزيل النموذج (148 MB) وتحليل التلاوة";
  const identity=()=>el("layout").value+"/"+el("chapter").value;
  let reviewed="";
  function show() {
    review.textContent="";apply.disabled=true;reviewed=identity();
    const index=verseIndex();
    if(!index || !transcript.length) return;
    const chapter=el("chapter").value;
    const refs=[];
    for(const [key,rows] of index) if(key.startsWith(chapter+"/"))
      refs.push([Number(key.split("/")[1]), rows.filter(r=>r.type==="word").map(r=>r.word).join(" ")]);
    const result=align(transcript,refs);
    info.textContent=result.length?"راجع رقم كل آية وتوقيتها قبل الإضافة.":"لم تظهر مطابقة كافية؛ تحقق من السورة المختارة.";
    for(const hit of result) {
      const row=document.createElement("fieldset");
      function input(title,type,value) {
        const label=document.createElement("label");label.textContent=title;
        const box=document.createElement("input");box.type=type;box.value=value;label.append(box);row.append(label);return box;
      }
      input("إضافة","checkbox","").checked=true;
      const number=input("الآية","number",hit.number);number.min=1;
      const a=input("من (ث)","number",hit.start/1000), b=input("إلى (ث)","number",hit.end/1000);a.step=b.step=".01";
      const sample=document.createElement("p");
      const refresh=()=>{const rows=index.get(chapter+"/"+number.value);sample.textContent=rows?rows.map(r=>r.word).join(" "):"رقم غير صالح";};
      number.oninput=refresh;refresh();row.append(sample);review.append(row);
    }
    apply.disabled=!result.length;
  }
  start.onclick=()=>{
    if(!verseIndex()) {info.textContent="نزّل حزمة الرواية أولاً";return;}
    if(busy) return;
    if(transcript.length) {
      window.captionEvent({type:"result",value:transcript});
      return;
    }
    transcript=[];show();busy=true;start.disabled=true;el("auto-cancel").disabled=false;
    info.textContent="جارٍ فتح النموذج…";api.start();
  };
  el("auto-cancel").onclick=()=>api.cancel();
  window.captionEvent=({type,value})=>{
    if(type==="status") {info.textContent=value;return;}
    busy=false;start.disabled=false;el("auto-cancel").disabled=true;
    if(type==="error") {info.textContent=value;return;}
    transcript=value;
    if(transcript.length && verseIndex() && el("detect-surah").checked) {
      const guess=detectChapter(transcript,verseIndex());
      if(guess) {
        el("chapter").value=String(guess);el("chapter").dispatchEvent(new Event("input"));
        show();info.textContent="السورة المقترحة: "+el("chapter").selectedOptions[0].text+". "+info.textContent;
      } else {
        show();info.textContent="لم تتضح السورة من الكلمات. اخترها من القائمة وراجع الاقتراحات.";
      }
    } else show();
    if(!transcript.length) info.textContent="لم يُتعرف على كلمات واضحة";
  };
  el("chapter").addEventListener("change",show);
  document.addEventListener("pack-ready",show);
  apply.onclick=()=>{
    if(reviewed!==identity() || !verseIndex()) {show();return;}
    try {
      const clips=[];
      for(const row of review.children) {
        const [enabled,n,a,b]=row.querySelectorAll("input");
        if(!enabled.checked) continue;
        const number=Number(n.value),start=Math.round(Number(a.value)*1000),end=Math.round(Number(b.value)*1000);
        if(!verseIndex().has(el("chapter").value+"/"+number)||!a.value||!b.value||!Number.isSafeInteger(start)||!Number.isSafeInteger(end)||start<0||end<=start)
          throw Error("تحقق من رقم الآية ووقت ظهورها");
        clips.push({number,start,end});
      }
      if(!clips.length) throw Error("اختر آية واحدة على الأقل");
      if(!api.begin()) throw Error("تعذر تجهيز المشروع");
      for(const clip of clips) {
        render(clip.number);
        if(!api.append(el("out").toDataURL(),clip.start,clip.end)) throw Error("تعذر حفظ إحدى الصور");
      }
      if(!api.commit()) throw Error("تعذر إدراج المقاطع");
    } catch(e) {api.discard();info.textContent=e.message;}
  };
}

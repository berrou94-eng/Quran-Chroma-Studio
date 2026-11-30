import {startCaptions} from "./captions.js";
import {coverage} from "./caption-font.js";
import packs from "./packs.json";
const el = id => document.getElementById(id);
const out = el("out");
const names = "الفاتحة|البقرة|آل عمران|النساء|المائدة|الأنعام|الأعراف|الأنفال|التوبة|يونس|هود|يوسف|الرعد|إبراهيم|الحجر|النحل|الإسراء|الكهف|مريم|طه|الأنبياء|الحج|المؤمنون|النور|الفرقان|الشعراء|النمل|القصص|العنكبوت|الروم|لقمان|السجدة|الأحزاب|سبأ|فاطر|يس|الصافات|ص|الزمر|غافر|فصلت|الشورى|الزخرف|الدخان|الجاثية|الأحقاف|محمد|الفتح|الحجرات|ق|الذاريات|الطور|النجم|القمر|الرحمن|الواقعة|الحديد|المجادلة|الحشر|الممتحنة|الصف|الجمعة|المنافقون|التغابن|الطلاق|التحريم|الملك|القلم|الحاقة|المعارج|نوح|الجن|المزمل|المدثر|القيامة|الإنسان|المرسلات|النبأ|النازعات|عبس|التكوير|الانفطار|المطففين|الانشقاق|البروج|الطارق|الأعلى|الغاشية|الفجر|البلد|الشمس|الليل|الضحى|الشرح|التين|العلق|القدر|البينة|الزلزلة|العاديات|القارعة|التكاثر|العصر|الهمزة|الفيل|قريش|الماعون|الكوثر|الكافرون|النصر|المسد|الإخلاص|الفلق|الناس".split("|");
names.forEach((name,i) => el("chapter").add(new Option(name, i+1)));
let importedFont=null, covers=null;
let backdrop = null;
let verses, loadedFont, busy = false;
const url = asset => "https://raw.githubusercontent.com/ali-ghamdan/quran-data-resources/" + packs.revision + "/" + asset.path;
async function getAsset(cache, asset, download) {
  const address = url(asset);
  const cached = await cache.match(address);
  if (cached) return cached.arrayBuffer();
  if (!download) throw Error("نزّل بيانات هذه الرواية أولاً.");
  const response = await fetch(address);
  if (!response.ok) throw Error("تعذر تنزيل بيانات الرواية");
  const bytes = await response.arrayBuffer();
  const header = new TextEncoder().encode("blob " + bytes.byteLength + "\0");
  const digest = await crypto.subtle.digest("SHA-1", await new Blob([header, bytes]).arrayBuffer());
  const hash = Array.from(new Uint8Array(digest), n => n.toString(16).padStart(2,"0")).join("");
  if (bytes.byteLength !== asset.size || hash !== asset.sha) throw Error("بيانات التنزيل غير مكتملة أو مختلفة");
  await cache.put(address, new Response(bytes));
  return bytes;
}
async function load(download) {
  if (busy) return;
  busy = true;
  el("layout").disabled = el("download").disabled = true;
  verses = null;
  preview();
  const layout = el("layout").value;
  const assets = packs.layouts[layout];
  el("download").textContent = "تنزيل الرواية · " + (assets.reduce((a,b)=>a+b.size,0)/1048576).toFixed(1) + " MiB";
  el("status").textContent = "جارٍ فتح بيانات الرواية…";
  try {
    const cache = await caches.open("quran-" + packs.revision);
    const [data, font] = await Promise.all(assets.map(asset => getAsset(cache,asset,download)));
    const face = await new FontFace("Mushaf",font).load();
    if (loadedFont) document.fonts.delete(loadedFont);
    document.fonts.add(face); loadedFont = face;
    const index = new Map();
    for (const row of JSON.parse(new TextDecoder().decode(data))) {
      const key = row.chapter_id + "/" + row.verse_id;
      if (!index.has(key)) index.set(key,[]);
      index.get(key).push(row);
    }
    verses = index;
    document.dispatchEvent(new Event("pack-ready"));
    el("download").textContent = "الرواية محفوظة";
  } catch (e) { el("status").textContent = e.message; }
  finally { busy = false; el("layout").disabled = false; el("download").disabled = !!verses; if(verses) preview(); }
}
function render(number) {
  const rows = verses.get(el("chapter").value + "/" + number);
  if (!rows) throw Error("رقم الآية غير موجود في هذه السورة والرواية");
  const lines = new Map();
  for (const row of rows) {
    if (!el("numbers").checked && row.type === "verse_number") continue;
    const key = row.page_id + "/" + row.line_id;
    if (!lines.has(key)) lines.set(key,[]);
    lines.get(key).push(row.word);
  }
  const [w,h] = {"16:9":[1920,1080],"9:16":[1080,1920],"1:1":[1080,1080]}[el("ratio").value];
  out.width=w; out.height=h;
  const ctx=out.getContext("2d");
  if(el("bg").value !== "transparent") {
    ctx.fillStyle=el("bg").value==="green" ? "#00ff00" : el("paper").value;
    ctx.fillRect(0,0,w,h);
  }
  if(backdrop) {
    const cover=Math.max(w/backdrop.width,h/backdrop.height);
    ctx.drawImage(backdrop,(w-backdrop.width*cover)/2,(h-backdrop.height*cover)/2,backdrop.width*cover,backdrop.height*cover);
  }
  ctx.direction="rtl"; ctx.textAlign="center"; ctx.textBaseline="alphabetic";
  const text = Array.from(lines.values(), words=>words.join(" "));
  const custom=el("caption-face").value==="imported";
  if(custom && !covers(text.join(" "))) throw Error("الخط المختار يفتقد محارف في هذه الآية؛ اختر خط الرواية.");
  ctx.font=custom?"100px ImportedMushaf":"100px Mushaf";
  const metrics=text.map(line=>ctx.measureText(line));
  const above=Math.max(1,...metrics.map(m=>m.actualBoundingBoxAscent));
  const below=Math.max(1,...metrics.map(m=>m.actualBoundingBoxDescent));
  const step=above+below+22, block=step*text.length-22;
  const scale=Math.min(Math.min(w,h)*Number(el("size").value)/10000,w*.92/Math.max(...metrics.map(m=>m.width)),h*.92/block);
  ctx.fillStyle=el("ink").value;
  const contentWidth=Math.max(...metrics.map(m=>m.width))*scale;
  const left=(w-contentWidth)*Number(el("horizontal").value)/100;
  const top=h*.04+(h*.92-block*scale)*Number(el("position").value)/100;
  if(el("preset").value==="lower") {
    ctx.fillStyle="rgba(8,23,19,.82)";ctx.fillRect(0,Math.max(0,top-h*.018),w,block*scale+h*.036);
    ctx.fillStyle=el("ink").value;
  }
  ctx.translate(left+contentWidth/2,top);
  ctx.scale(scale,scale);
  if(el("shadow").checked) { ctx.shadowColor="#121212";ctx.shadowBlur=5;ctx.shadowOffsetY=3; }
  for(const [i,line] of text.entries()) {
    const y=above+i*step;
    if(el("outline").checked) { ctx.lineWidth=2.5;ctx.lineJoin="round";ctx.strokeStyle="#222";ctx.strokeText(line,0,y); }
    ctx.fillText(line,0,y);
  }
}
function range() {
  const first=Number(el("verse").value), last=Number(el("last").value||first);
  if (!Number.isInteger(first)||!Number.isInteger(last)||first<1||last<first||last>286) throw Error("تحقق من نطاق الآيات");
  for(let i=first;i<=last;i++) if(!verses.has(el("chapter").value+"/"+i)) throw Error("النطاق يتجاوز آيات السورة");
  return [first,last];
}
function preview() {
  el("save").disabled=el("add").disabled=true;
  out.width=out.width;
  if(!verses) return;
  try {
    const [first,last]=range(); render(first);
    el("status").textContent="معاينة الآية " + first + " · عدد الصور " + (last-first+1);
    el("save").disabled=false;
    el("add").disabled=!window.AndroidPng || first!==last;
  } catch(e) { el("status").textContent=e.message; }
}
el("save").onclick=async()=>{
  try {
    const [first,last]=range();
    for(let i=first;i<=last;i++) {
      render(i); const data=out.toDataURL();
      if(window.AndroidPng) { if(!AndroidPng.save(data)) throw Error("تعذر حفظ الآية "+i); }
      else { const a=document.createElement("a");a.href=data;a.download="ayah-"+i+".png";a.click(); }
    }
    preview(); el("status").textContent="اكتمل حفظ الصور";
  } catch(e) { el("status").textContent=e.message; }
};
el("add").onclick=()=>window.AndroidPng.add(out.toDataURL());
el("layout").onchange=()=>load(false);
el("download").onclick=()=>load(true);
document.querySelectorAll("input,select:not(#layout)").forEach(e=>e.oninput=preview);
load(false);

el("backdrop").onchange=async()=>{
  try {
    const file=el("backdrop").files[0]; if(!file) return;
    const bitmap=await createImageBitmap(file);
    backdrop?.close(); backdrop=bitmap; preview();
  } catch(e) { el("status").textContent="تعذرت قراءة الخلفية"; }
};
el("clearBackdrop").onclick=()=>{ backdrop?.close();backdrop=null;el("backdrop").value="";preview(); };

el("preset").onchange=()=>{
  const preset=el("preset").value;
  el("ink").value=preset==="gold"?"#f2d490":"#ffffff";
  el("position").value=preset==="lower"?"90":"50";
  el("shadow").checked=preset==="gold";el("bg").value="transparent";preview();
};
el("font-file").onchange=async()=>{
  try {
    const file=el("font-file").files[0];if(!file) return;
    if(file.size>16*1024*1024) throw Error("الحد الأقصى للخط 16 MB");
    const bytes=await file.arrayBuffer(), check=coverage(bytes);
    const face=await new FontFace("ImportedMushaf",bytes).load();
    if(importedFont) document.fonts.delete(importedFont);
    document.fonts.add(face);importedFont=face;covers=check;
    const select=el("caption-face");select.options.length=1;select.add(new Option(file.name,"imported"));
    select.value="imported";preview();
  } catch(e) {el("status").textContent=e.message;}
};
startCaptions(()=>verses,render);

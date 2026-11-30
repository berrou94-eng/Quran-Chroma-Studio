// The upstream library can render a chapter heading even when the verse selection is empty.
import packs from "./packs.json";
export async function validateSelection(layout, chapter, verse) {
  const asset=packs.layouts[layout][0];
  const cache=await caches.open("quran-"+packs.revision);
  const url="https://raw.githubusercontent.com/ali-ghamdan/quran-data-resources/"+packs.revision+"/"+asset.path;
  const data=await cache.match(url);
  if(!data) throw Error("نزّل حزمة الرواية في محرر الآية أولاً");
  if(!(await data.json()).some(row=>row.chapter_id===chapter && row.verse_id===verse && row.type==="word"))
    throw Error("تحقق من الآية والرواية");
}

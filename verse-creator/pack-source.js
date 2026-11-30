import packs from "./packs.json";
const prefix="https://raw.githubusercontent.com/ali-ghamdan/quran-data-resources/";
export async function storedResource(source) {
  const legacy=prefix+"refs/heads/master/";
  if(!source.startsWith(legacy)) throw Error("Unknown Quran asset");
  const path=source.slice(legacy.length);
  if(!Object.values(packs.layouts).some(assets=>assets.some(asset=>asset.path===path))) throw Error("Unknown Quran asset");
  const cache=await caches.open("quran-"+packs.revision);
  const response=await cache.match(prefix+packs.revision+"/"+path);
  if(!response) throw Error("نزّل حزمة الرواية أولاً");
  return response;
}

import { fileURLToPath } from "node:url";
const adapter=fileURLToPath(new URL("./pack-source.js",import.meta.url));
export default {
  plugins: [{
    name:"offline-quran-assets",
    enforce:"pre",
    transform(code,id) {
      if(!id.includes("/quran-image-creator/dist/esm/")) return;
      // Adapt the two browser I/O modules in the locked 2.1.0 distribution.
      // The upstream layout, text shaping and canvas renderer run unchanged.
      if(id.endsWith("/fontFace-C27HBJT7.js")) {
        const key="const fontFace2 = new FontFace(";
        if(!code.includes(key)) this.error("Unsupported Quran font loader");
        return 'import {storedResource} from '+JSON.stringify(adapter)+';\n'+code.replace(key,
          'if(this.isLoaded(name)) return; if(isUrl(source)) source=await (await storedResource(source)).arrayBuffer(); '+key);
      }
      if(id.endsWith("/database-SG4BJXZY.js")) {
        const key="await fetch(url)";
        if(!code.includes(key)) this.error("Unsupported Quran database loader");
        return 'import {storedResource} from '+JSON.stringify(adapter)+';\n'+code.replace(key,"await storedResource(url)")
          .replace("this.path = path;",'this.path = "verified-pack-v1-" + path;');
      }
    }
  }],
  build: { rollupOptions: { input: ["index.html","page.html"], external: ["@napi-rs/canvas",/^node:/] } }
};

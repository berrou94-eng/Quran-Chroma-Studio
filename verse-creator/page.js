import { validateSelection } from "./validate.js";
import QuranImageCreator from "quran-image-creator";
const el=id=>document.getElementById(id);
const out=el("out");
el("generate").onclick=async()=>{
 el("save").disabled=true; el("generate").disabled=true; el("status").textContent="جارٍ تحميل بيانات المصحف وإنشاء الصورة...";
 try {
 const chapter=Number(el("chapter").value), verse=Number(el("verse").value);
 if(!Number.isInteger(chapter)||chapter<1||chapter>114||!Number.isInteger(verse)||verse<1||verse>286) throw Error("تحقق من رقم السورة والآية");
 await validateSelection(el("layout").value, chapter, verse);
 const source=document.createElement("canvas"); source.width=1920; source.height=1920;
 const result=await QuranImageCreator({layout:el("layout").value,selection:[{chapter,from:verse,to:verse}],width:1920,centerVerses:true,theme:{backgroundColor:"#000000",foregroundColor:"#ffffff"},loadPageNumber:{pagesEnd:false,sectionsEnd:false}},"image/png","base64",source);
 const img=new Image(); img.src=result.data; await img.decode();
 source.width=img.width;source.height=img.height;
 const sc=source.getContext("2d");sc.drawImage(img,0,0);
 const pixels=sc.getImageData(0,0,source.width,source.height);
 for(let i=0;i<pixels.data.length;i+=4){const a=Math.max(pixels.data[i],pixels.data[i+1],pixels.data[i+2]);pixels.data[i+3]=Math.round(pixels.data[i+3]*a/255);pixels.data[i]=pixels.data[i+1]=pixels.data[i+2]=255;}
 sc.putImageData(pixels,0,0);
 const [w,h]=({"16:9":[1920,1080],"9:16":[1080,1920],"1:1":[1080,1080]})[el("ratio").value];out.width=w;out.height=h;
 const ctx=out.getContext("2d");if(el("bg").value==="green"){ctx.fillStyle="#00ff00";ctx.fillRect(0,0,w,h);}
 const scale=Math.min(w*.94/source.width,h*.90/source.height);ctx.drawImage(source,(w-source.width*scale)/2,(h-source.height*scale)/2,source.width*scale,source.height*scale);
 el("save").disabled=false;el("status").textContent="راجع الآية والرواية قبل الحفظ.";
 }catch(e){el("status").textContent=String(e.message||e);}finally{el("generate").disabled=false;}
};
el("save").onclick=()=>{if(window.AndroidPng){window.AndroidPng.save(out.toDataURL("image/png"));return;}out.toBlob(blob=>{if(!blob)return;const a=document.createElement("a");a.href=URL.createObjectURL(blob);a.download="ayah.png";a.click();setTimeout(()=>URL.revokeObjectURL(a.href),10000);},"image/png");};

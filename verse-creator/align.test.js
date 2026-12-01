import test from "node:test";
import assert from "node:assert/strict";
import {align,detectChapter} from "./align.js";
const verses=[[1,"قُلْ هُوَ ٱللَّهُ أَحَدٌ"],[2,"ٱللَّهُ ٱلصَّمَدُ"]];
test("identifies verse references while leaving unrelated speech uncaptioned",()=>{
  const cues=align([[120,1900,"قل هو الله أحد"],[2100,3500,"الله الصمد"],[4000,5100,"صوت مختلف تماما"]],verses);
  assert.deepEqual(cues,[{number:1,start:120,end:1900},{number:2,start:2100,end:3500}]);
});
test("splits a recognized phrase containing two verses",()=>{
  const cues=align([[0,6000,"قل هو الله أحد الله الصمد",[[100,200],[200,450],[450,800],[800,1600],[3700,3900],[3900,5900]]]],verses);
  assert.deepEqual(cues,[{number:1,start:100,end:1600},{number:2,start:3700,end:5900}]);
});

test("detects a distinctive opening and abstains when two surahs share it",()=>{
  const rows=text=>text.split(" ").map(word=>({word,type:"word"}));
  const index=new Map([["112/1",rows("قل هو الله أحد")],["113/1",rows("قل أعوذ برب الفلق")],
    ["114/1",rows("قل أعوذ برب الناس")]]);
  assert.equal(detectChapter([[0,3000,"قل هو الله أحد"]],index),112);
  assert.equal(detectChapter([[0,3000,"قل أعوذ برب"]],index),null);
});

test("handles merged words in a distinctive short verse",()=>{
  const rows=text=>text.split(" ").map(word=>({word,type:"word"}));
  const index=new Map([["112/1",rows("قل هو الله أحد")],["2/1",rows("الم")]]);
  const heard=[[0,2600,"قلهوالله احد"]];
  assert.equal(detectChapter(heard,index),112);
  assert.deepEqual(align(heard,verses),[{number:1,start:0,end:2600}]);
});

test("does not invent boundaries in an untimed multi-verse phrase",()=>{
  assert.deepEqual(align([[47000,54000,"قل هو الله أحد الله الصمد"]],verses),[]);
});

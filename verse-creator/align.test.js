import test from "node:test";
import assert from "node:assert/strict";
import {align} from "./align.js";
const verses=[[1,"قُلْ هُوَ ٱللَّهُ أَحَدٌ"],[2,"ٱللَّهُ ٱلصَّمَدُ"]];
test("identifies verse references while leaving unrelated speech uncaptioned",()=>{
  const cues=align([[120,1900,"قل هو الله أحد"],[2100,3500,"الله الصمد"],[4000,5100,"صوت مختلف تماما"]],verses);
  assert.deepEqual(cues,[{number:1,start:120,end:1900},{number:2,start:2100,end:3500}]);
});
test("splits a recognized phrase containing two verses",()=>{
  const cues=align([[0,6000,"قل هو الله أحد الله الصمد"]],verses);
  assert.deepEqual(cues,[{number:1,start:0,end:4000},{number:2,start:4000,end:6000}]);
});

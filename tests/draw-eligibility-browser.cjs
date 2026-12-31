const {chromium}=require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const assert=require('node:assert/strict');
const {pathToFileURL}=require('node:url');
const path=require('node:path');
(async()=>{
 const browser=await chromium.launch({channel:'chrome',headless:true});
 try {
  for(const file of ['recovered-legx/ocr.html']) {
   const page=await browser.newPage();
   await page.route('https://**/*',r=>r.abort());
   await page.clock.install();
   await page.goto(pathToFileURL(path.resolve(file)).href);
   const expected=['AB-CD','ABCD','Luigi','Maria','Mario'].sort();
   const pool=await page.evaluate(()=>{
    rosterEl.value='Mario';myNameEl.value='Mario';mergeToggleEl.checked=false;
    minPtsEl.value='7.200.000';maxPtsEl.value='10.000.000';
    rawDets=[['Mario',7200000],['Maria',8000000],['Maria',9000000],['Luigi',10000000],
      ['Fuori',7199999],['Oltre',10000001],['AB-CD',8500000],['ABCD',8500000]]
      .map(([name,points])=>({name,points,source:'test'}));
    manualPlayers=[];
    localStorage.setItem('legx-winner-history',JSON.stringify([{name:'Maria',pts:8000000,pool:5,ts:1}]));
    rebuild();
    return drawCandidates(players).map(i=>players[i].name).sort();
   });
   assert.deepEqual(pool,expected,'Range bounds inclusive; roster, own name, equal scores and previous winner do not exclude participants');
   for(let draw=0;draw<10;draw++) {
    await page.evaluate(()=>extractBtn.click());
    await page.clock.runFor(1700);
    const result=await page.evaluate(()=>({
     winner:currentWinnerData.name,pool:currentWinnerData.pool,
     candidates:drawCandidates(players).map(i=>players[i].name).sort(),
     history:loadWinnerHistory().length
    }));
    assert.ok(expected.includes(result.winner));assert.equal(result.pool,5,'Duplicate rows give only one entry per name');
    assert.deepEqual(result.candidates,expected,'Drawing does not remove any participant');
    assert.equal(result.history,draw+2);
   }
   await page.evaluate(()=>extractBtn.click());
   await page.clock.runFor(160);
   await page.evaluate(()=>{minPtsEl.value='9.000.000';recomputeEligibility();});
   await page.clock.runFor(2000);
   assert.equal(await page.evaluate(()=>loadWinnerHistory().length),11,'Range change cancels pending draw');
   if(file.startsWith('recovered-legx/')) {
    const imported=await page.evaluate(()=>{
     minPtsEl.value='0';maxPtsEl.value='100';
     return window.legxReceiveScan({schema:'legx-scanner-v1',players:[{name:'X',points:42},{name:'Y',points:0}]});
    });
    assert.equal(imported,true);
    assert.deepEqual(await page.evaluate(()=>drawCandidates(players).map(i=>players[i].name).sort()),['X','Y']);
   }
   console.log(file+': draw eligibility and repeated-draw checks passed');
   await page.close();
  }
 } finally {await browser.close();}
})().catch(error=>{console.error(error);process.exit(1);});

const {chromium}=require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const assert=require('node:assert/strict');
const {pathToFileURL}=require('node:url');
const path=require('node:path');
(async()=>{
const browser=await chromium.launch({channel:'chrome',headless:true});
for(const file of ['recovered-legx/ocr.html']){
 const page=await browser.newPage();
 await page.route('https://**/*',r=>r.abort());
 await page.goto(pathToFileURL(path.resolve(file)).href);
 await page.evaluate(()=>{
  rosterEl.value='Mario\nVecchio';
  localStorage.setItem('legx-roster','Mario\nVecchio');
  mergedPlayers=[{name:'Mario',points:1000000,eligible:false},{name:'Maria',points:1000000,eligible:true},{name:'Maria',points:1000000,eligible:true}];
  players=mergedPlayers.filter(p=>p.eligible);
 });
 await page.click('#rosterScanPreview');
 assert.equal(await page.inputValue('#rosterScanNames'),'Mario\nMaria');
 const changes=await page.textContent('#rosterScanChanges');
 assert.ok(changes.includes('Aggiunti (1): Maria')&&changes.includes('Rimossi (1): Vecchio'));
 await page.click('#rosterScanSave');
 assert.equal(await page.inputValue('#roster'),'Mario\nVecchio','Locked roster must not change');
 await page.evaluate(()=>setRosterLocked(false));
 await page.click('#rosterScanSave');
 assert.equal(await page.inputValue('#roster'),'Mario\nMaria');
 assert.equal(await page.evaluate(()=>localStorage.getItem('legx-roster')),'Mario\nMaria');
 assert.equal(await page.evaluate(()=>mergedPlayers.length),3);
 await page.fill('#rosterScanNames','');
 await page.click('#rosterScanSave');
 assert.equal(await page.inputValue('#roster'),'Mario\nMaria');
 if(file.startsWith('recovered-legx/')) {
  const result=await page.evaluate(()=>window.legxReceiveRosterScan({schema:'legx-roster-scan-v1',names:['Maria','Nuovo','Nuovo','李明']}));
  assert.equal(result,true);
  assert.equal(await page.inputValue('#rosterScanNames'),'Maria\nNuovo\n李明');
  assert.equal(await page.inputValue('#roster'),'Mario\nMaria','Native import only opens preview');
  await page.click('#rosterScanPreview');
  assert.equal(await page.inputValue('#rosterScanNames'),'Maria\nNuovo\n李明','Preview retains the native names-only scan');
  const rejected=await page.evaluate(()=>window.legxReceiveRosterScan({schema:'legx-roster-scan-v1',names:[]}));
  assert.equal(rejected,false);
  assert.equal(await page.inputValue('#roster'),'Mario\nMaria');
 }
 await page.reload();
 assert.equal(await page.inputValue('#roster'),'Mario\nMaria','Roster survives reload');
 await page.evaluate(()=>{localStorage.removeItem('legx-roster');localStorage.removeItem('legx-roster-seed');});
 await page.close();console.log(file+': browser roster sync checks passed');
}
await browser.close();
})().catch(e=>{console.error(e);process.exit(1)});

const {chromium}=require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const assert=require('node:assert/strict');
const {pathToFileURL}=require('node:url');
const path=require('node:path');
(async()=>{
 const browser=await chromium.launch({channel:'chrome',headless:true});
 try {
  const page=await browser.newPage({viewport:{width:393,height:600}});
  await page.route('https://**/*',r=>r.abort());
  await page.goto(pathToFileURL(path.resolve('recovered-legx/ocr.html')).href);
  await page.evaluate(()=>{document.body.classList.add('native-scanner');document.body.dataset.mode='roster';});
  assert.equal(await page.locator('#rosterBox').isVisible(),true);
  for(const id of ['pointsRangeBox','selfNameBox','mergeOptionsBox','dropZone','readBtn','rosterScanPreview'])
   assert.equal(await page.locator('#'+id).isVisible(),false,id+' must not distract from native roster task');
  assert.equal(await page.evaluate(()=>window.legxReceiveRosterScan({schema:'legx-roster-scan-v1',names:['Mario','Maria']})),true);
  assert.equal(await page.locator('#rosterScanPanel').isVisible(),true);
  assert.equal(await page.locator('#rosterScanSave').isVisible(),true);
  await page.evaluate(()=>window.legxReceiveRosterScan({
    schema:'legx-roster-scan-v1',names:['yuki09afll','Eltoto6'],reviews:[{
      name:'yuki09afll',alternatives:['yukio9aflI'],
      thumbnail:'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+a0uUAAAAASUVORK5CYII='
    }]
  }));
  assert.equal(await page.inputValue('#rosterScanNames'),'yuki09afll\nEltoto6','List contains only chosen names');
  assert.equal(await page.locator('#rosterOcrReview').isVisible(),true);
  await page.locator('#rosterOcrReviewTitle').click();
  assert.equal(await page.locator('#rosterOcrReviewRows img').count(),1);
  assert.ok((await page.locator('#rosterOcrReviewRows').textContent()).includes('yukio9aflI'));
  await page.evaluate(()=>window.legxReceiveRosterScan({schema:'legx-roster-scan-v1',names:['Mario']}));
  assert.equal(await page.locator('#rosterOcrReview').isVisible(),false,'New clean import clears old review cards');

  await page.evaluate(()=>{document.body.dataset.mode='draw';});
  assert.equal(await page.locator('#pointsRangeBox').isVisible(),true);
  assert.equal(await page.locator('#rosterBox').isVisible(),false);
  console.log('Native roster/draw layout and review workflow: passed');
 } finally {await browser.close();}
})().catch(error=>{console.error(error);process.exit(1);});

import asyncio,json,os,shutil
from pathlib import Path
from playwright.async_api import async_playwright
async def main():
 root=Path(__file__).resolve().parents[1];out=root/'build/office'
 async with async_playwright() as p:
  browser=await p.chromium.launch(executable_path=os.environ.get('GL_CHROMIUM') or shutil.which('chromium'),args=['--no-sandbox','--disable-dev-shm-usage'])
  page=await browser.new_page(viewport={'width':1100,'height':950},device_scale_factor=1)
  errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
  await page.goto((out/'word.html').as_uri());await page.wait_for_function('window.glReady===true')
  assert await page.locator('.page').count()>=2
  assert await page.locator('.page table').count()>0
  assert await page.locator('.page img').evaluate_all('(imgs)=>imgs.every(i=>i.complete&&i.naturalWidth>0)')
  assert await page.locator('body').evaluate('(e)=>getComputedStyle(e).backgroundColor')=='rgb(255, 255, 255)'
  await page.screenshot(path=str(out/'word-preview.png'))
  await page.goto((out/'book.html').as_uri());await page.wait_for_function('window.glReady===true')
  assert await page.locator('#sheet0').is_visible()
  assert await page.locator('#sheet0 .office-chart').evaluate_all('(imgs)=>imgs.length===1&&imgs.every(i=>i.complete&&i.naturalWidth>0)')
  await page.screenshot(path=str(out/'book-preview.png'))
  await page.locator('[data-sheet="1"]').click();assert await page.locator('#sheet1').is_visible();assert not await page.locator('#sheet0').is_visible()
  await page.screenshot(path=str(out/'book-line.png'))
  await page.locator('[data-sheet="2"]').click();assert await page.locator('#sheet2 .office-chart').evaluate_all('(imgs)=>imgs.length===1&&imgs.every(i=>i.complete&&i.naturalWidth>0)')
  await page.screenshot(path=str(out/'book-pie.png'))
  await page.goto((out/'escaping.html').as_uri());await page.wait_for_function('window.glReady===true');assert not await page.evaluate('!!window.BAD')
  assert not errors,errors
  await browser.close();print('PASS browser layout: Word pages, images/charts, workbook tabs, black-on-white, safe escaping; no JavaScript errors')
asyncio.run(main())

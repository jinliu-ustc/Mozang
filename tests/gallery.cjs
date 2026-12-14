// npm install --no-save playwright && npx playwright install chromium
// node tests/gallery.cjs
const { chromium } = require('playwright');
const assert = require('node:assert/strict');
const path = require('node:path');
const { pathToFileURL } = require('node:url');
const { createHash } = require('node:crypto');
const sha = data => createHash('sha256').update(data).digest('hex');
(async () => {
  const browser = await chromium.launch({
    executablePath: process.env.CHROMIUM_PATH || undefined,
    args: process.env.CHROMIUM_PATH ? ['--disable-gpu','--disable-software-rasterizer'] : []
  });
  try {
    const p = await browser.newPage({
      isMobile: true, hasTouch: true, viewport: {width: 360, height: 780}
    });
    const errors = [];
    const http = [];
    p.on('pageerror', e => errors.push(e.message));
    p.on('request', r => { if (/^https?:/.test(r.url())) http.push(r.url()); });
    p.setDefaultTimeout(8000);
    const tap = selector => p.locator(selector).first().tap();
    const visible = selector => p.waitForSelector(selector);
    const state = () => p.evaluate(() => ({...pose}));
    const back = () => p.evaluate(() => window.mogeBack());
    await p.goto(pathToFileURL(path.resolve(__dirname, '../web/index.html')).href);
    await visible('#firstAdd');
    assert.equal(await p.isVisible('#notice'),false);
    const sample = async (width,height) => {
      const str=await p.evaluate(([w,h])=>{
        const c=document.createElement('canvas');c.width=w;c.height=h;
        const g=c.getContext('2d'),fill=g.createLinearGradient(0,0,w,h);
        fill.addColorStop(0,'#be6728');fill.addColorStop(1,'#2d3c56');
        g.fillStyle=fill;g.fillRect(0,0,w,h);
        g.fillStyle='#eee';g.fillRect(w/2,h/2,w/3,h/3);
        return c.toDataURL('image/png').split(',')[1];
      },[width,height]);
      return Buffer.from(str,'base64');
    };
    const wide=await sample(840,380), tall=await sample(360,640);
    const images=Array.from({length:100},(_,i)=>({
      name:i+'.png',mimeType:'image/png',buffer:i%2?tall:wide
    }));
    const add=async(button, via, files)=>{
      await tap(button);
      const pick=p.waitForEvent('filechooser');
      await tap(via);
      const chooser=await pick;
      assert.equal(chooser.isMultiple(),true);
      await chooser.setFiles(files);
      await p.waitForFunction(()=>document.querySelector('#busy').hidden,undefined,{timeout:60000});
    };
    await add('#firstAdd','#fromAlbum',images);
    await visible('#wall img.shown');
    assert.equal(await p.locator('#wall button').count(),100);
    const r=await p.locator('#wall button').evaluateAll(bs=>bs.slice(0,3).map(b=>[b.offsetTop,b.offsetLeft]));
    assert.ok(r[0][0]===r[1][0]&&r[0][1]<r[1][1]&&r[2][0]>r[0][0]);
    await p.evaluate(()=>window.scrollTo(0,document.body.scrollHeight));
    await visible('#wall button:last-child img.shown');
    assert.ok(await p.locator('#wall img[src]').count()<30);
    await tap('#wall button:last-child');
    await visible('#original');
    assert.equal(await p.locator('#position').innerText(),'100 / 100');
    await back();
    assert.ok(await p.evaluate(()=>scrollY>3500));
    await add('#add','#fromFiles',[images[0],{name:'bad.txt',mimeType:'text/plain',buffer:Buffer.from('bad')}]);
    await p.waitForFunction(()=>document.querySelectorAll('#wall button').length===101);
    await visible('#wall button:first-child img.shown');
    assert.match(await p.innerText('#toast'),/1 个文件/);
    console.log('PASS · 双列、100 张连续滚动、按需加载、相册与文件导入、非图片处理');
    await tap('#wall button');await visible('#original');
    assert.equal(await p.locator('#original').evaluate(img=>img.naturalWidth),840);
    const cd=await p.context().newCDPSession(p);
    const touch=(type,points)=>cd.send('Input.dispatchTouchEvent',{type,touchPoints:points.map(([x,y],id)=>({x,y,id}))});
    const pinch=async()=>{
      await touch('touchStart',[[140,360],[220,360]]);
      for(let i=1;i<=4;i++)await touch('touchMove',[[140-i*12,360],[220+i*12,360]]);
      await touch('touchEnd',[]);
      assert.ok((await state()).z>1.8);
    };
    await pinch();
    await tap('#zoom');assert.equal((await state()).z,1);
    await touch('touchStart',[[288,372]]);await touch('touchMove',[[67,369]]);await touch('touchEnd',[]);
    await p.waitForFunction(()=>document.querySelector('#position').textContent==='2 / 101');
    await visible('#original');await tap('#previous');await visible('#original');
    assert.equal(await p.innerText('#position'),'1 / 101');
    await p.touchscreen.tap(192,355);await p.touchscreen.tap(192,355);
    assert.ok((await state()).z>1.1);
    await tap('#edit');await pinch();
    await touch('touchStart',[[200,350]]);await touch('touchMove',[[250,397]]);await touch('touchEnd',[]);
    const pose=await state();assert.notEqual(pose.x,.5);
    await tap('#save');await visible('#viewBar');
    await back();await p.reload();
    await visible('#wall button:first-child img.shown');
    await tap('#wall button');await visible('#original');await tap('#edit');
    assert.deepEqual(await state(),pose);
    const bytes=await p.evaluate(async()=>Array.from(new Uint8Array(await (await read(FULL,activeId)).arrayBuffer())));
    assert.equal(sha(Buffer.from(bytes)),sha(wide));
    await tap('#reset');assert.deepEqual(await state(),{x:.5,y:.5,z:1});
    await back();await tap('#edit');assert.deepEqual(await state(),pose);
    await back();
    console.log('PASS · 双指缩放、双击、左右滑动、封面取景、重开还原、原图哈希一致');
    await tap('#remove');await back();assert.equal(await p.isVisible('#original'),true);
    await tap('#remove');await tap('#yes');
    await visible('#wall button:first-child img.shown');
    assert.deepEqual(await p.evaluate(async()=>[(await read(FULL)).length,(await read(THUMB)).length]),[100,100]);
    assert.equal(await back(),false);
    assert.deepEqual(errors,[]);assert.deepEqual(http,[]);
    console.log('PASS · 返回与移除确认、同步清除副本和缩略图、无 HTTP 请求、无页面异常');
  } finally {await browser.close();}
})().catch(e=>{console.error(e);process.exitCode=1;});

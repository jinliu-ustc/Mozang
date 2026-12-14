// Exercise the native file-input contract and the local browser fallback.
// The chooser supplies test files here; actual OS permission dialogs need a device.
const {chromium}=require('playwright');
const {strict:assert}=require('node:assert');
const path=require('node:path');
const fs=require('node:fs');
const os=require('node:os');
const html=fs.readFileSync(path.join(__dirname,'../web/index.html'),'utf8');
(async()=>{
  const browser=await chromium.launch({
    executablePath:process.env.CHROMIUM_PATH||undefined,
    args:process.env.CHROMIUM_PATH?['--disable-gpu','--disable-software-rasterizer']:[]
  });
  const folder=fs.mkdtempSync(path.join(os.tmpdir(),'mozang-album-'));
  try{
    const page=await browser.newPage({isMobile:true,hasTouch:true,viewport:{width:390,height:820}});
    const errors=[];
    page.on('pageerror',err=>errors.push(err.message));
    page.setDefaultTimeout(9000);
    await page.route('https://*.invalid/**',route=>{
      const platform=new URL(route.request().url()).hostname.split('.')[0];
      route.fulfill({contentType:'text/html',body:html.replace('data-platform="web"','data-platform="'+platform+'"')});
    });
    async function choose(first=true){
      await page.tap(first?'#firstAdd':'#add');
      const request=page.waitForEvent('filechooser');
      await page.tap('#fromCollection');
      const chooser=await request;
      assert.equal(chooser.isMultiple(),true);
      return chooser;
    }
    await page.goto('https://android.invalid/');
    const samples=await page.evaluate(()=>{
      const c=document.createElement('canvas');c.width=90;c.height=70;
      const g=c.getContext('2d');
      return Array.from({length:6},(_,i)=>{
        g.fillStyle='hsl('+i*40+' 60% 50%)';g.fillRect(0,0,90,70);
        return c.toDataURL('image/png').split(',')[1];
      });
    });
    const files=samples.map((v,i)=>({name:i+'.png',mimeType:'image/png',buffer:Buffer.from(v,'base64')}));
    const first=await choose();
    assert.equal(await first.element().getAttribute('accept'),'application/x-mozang-album');
    await first.setFiles(files);
    await page.waitForSelector('#wall button:nth-child(6) img.shown');
    assert.equal(await page.innerText('#count'),'6 幅');
    const stored=await page.evaluate(async()=>Promise.all(ids.map(async id=>Array.from(new Uint8Array(await (await read(FULL,id)).arrayBuffer())))));
    assert.deepEqual(stored,files.map(file=>[...file.buffer]));
    const next=await choose(false);
    await next.setFiles(Array.from({length:115},(_,i)=>({...files[i%6],name:i+'.png'})));
    await page.tap('#stopBatch');
    await page.waitForSelector('#busy',{state:'hidden'});
    const total=await page.locator('#wall button').count();
    assert.ok(total>=6&&total<121);
    await page.reload();
    await page.waitForSelector('#wall img.shown');
    assert.equal(await page.locator('#wall button').count(),total);
    console.log('PASS · 整册入口、批量文件交接、原图顺序、中途停止和重新打开');
    fs.mkdirSync(path.join(folder,'sub'));
    for(const file of files)fs.writeFileSync(path.join(folder,file.name),file.buffer);
    fs.writeFileSync(path.join(folder,'sub','nested.png'),files[0].buffer);
    fs.writeFileSync(path.join(folder,'readme.txt'),'skip this');
    await page.goto('https://web.invalid/');
    const browse=await choose();
    assert.equal(await browse.element().evaluate(el=>el.webkitdirectory),true);
    await browse.setFiles(folder);
    await page.waitForSelector('#wall img.shown');
    assert.equal(await page.locator('#wall button').count(),6);
    assert.deepEqual(errors,[]);
    console.log('PASS · 文件夹导入，忽略子目录和非图片文件');
  }finally{
    await browser.close();fs.rmSync(folder,{recursive:true,force:true});
  }
})().catch(e=>{console.error(e);process.exitCode=1;});

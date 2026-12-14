// node tests/reorder.cjs — simulate an upgrade from 0.3, with no fixture files.
const {chromium}=require('playwright');
const assert=require('node:assert/strict');
const path=require('node:path');

(async()=>{
  const browser=await chromium.launch({
    executablePath:process.env.CHROMIUM_PATH || undefined,
    args:process.env.CHROMIUM_PATH ? ['--disable-gpu','--disable-software-rasterizer'] : []
  });
  try{
    const p=await browser.newPage({isMobile:true,hasTouch:true,viewport:{width:360,height:780}});
    const errors=[];
    p.on('pageerror',e=>errors.push(e.message));
    p.setDefaultTimeout(6000);
    // Serve both pages from the same mock origin. No network or old APK needed.
    const url='https://mozang.invalid/';
    const app={path:path.resolve(__dirname,'../web/index.html'),contentType:'text/html'};
    await p.route(url,route=>route.fulfill(app));
    await p.route(url,route=>route.fulfill({contentType:'text/html',body:'<html></html>'}),{times:1});
    await p.goto(url);
    const sample=await p.evaluate(async()=>{
      const canvas=document.createElement('canvas'),g=canvas.getContext('2d');
      canvas.width=120;canvas.height=150;
      const png=()=>new Promise(resolve=>canvas.toBlob(resolve,'image/png'));
      const photos=[];
      for(let i=1;i<=20;i++){
        g.fillStyle='hsl('+i*17+' 60% 45%)';g.fillRect(0,0,120,150);
        g.fillStyle='white';g.fillText(String(i),56,70);
        const blob=await png();
        g.fillRect(0,0,10,10);
        photos.push([blob,await png()]);
      }
      const req=indexedDB.open('mozang',1);
      req.onupgradeneeded=()=>{
        req.result.createObjectStore('photos',{autoIncrement:true});
        req.result.createObjectStore('covers');
      };
      const db=await new Promise((ok,fail)=>{req.onsuccess=()=>ok(req.result);req.onerror=()=>fail(req.error);});
      const tx=db.transaction(['photos','covers'],'readwrite');
      photos.forEach(([blob,thumb],i)=>{
        if(i===3)return; // A photo was deleted in the old version.
        tx.objectStore('photos').put(blob,i+1);
        tx.objectStore('covers').put({thumb,pose:{x:.4,y:.6,z:2}},i+1);
      });
      await new Promise((ok,fail)=>{tx.oncomplete=ok;tx.onabort=()=>fail(tx.error);});
      db.close();
      return Promise.all(photos.at(-1).map(async b=>Array.from(new Uint8Array(await b.arrayBuffer()))));
    });
    const order=async()=>p.locator('#wall button[data-id]').evaluateAll(bs=>bs.map(b=>Number(b.dataset.id)));
    const reload=async expected=>{
      await p.reload();
      await p.waitForSelector('#wall img.shown');
      assert.deepEqual(await order(),expected);
    };
    const old=Array.from({length:20},(_,i)=>20-i).filter(n=>n!==4);
    await reload(old);
    const cd=await p.context().newCDPSession(p);
    const touch=(type,x,y)=>cd.send('Input.dispatchTouchEvent',{type,touchPoints:x===undefined?[]:[{id:0,x,y}]});
    const center=async id=>{
      const r=await p.locator('#wall button[data-id="'+id+'"]').boundingBox();
      return [r.x+r.width/2,r.y+r.height/2];
    };
    const [x,y]=await center(20),[u,v]=await center(17);
    await touch('touchStart',x,y);
    await p.waitForTimeout(600);
    for(let i=1;i<=8;i++)await touch('touchMove',x+(u-x)*i/8,y+(v-y)*i/8);
    await touch('touchEnd');
    const moved=old.slice(1);moved.splice(3,0,20);
    await p.waitForFunction(()=>document.querySelectorAll('#wall button[data-id]')[3]?.dataset.id==='20');
    assert.deepEqual(await order(),moved);
    assert.ok(!await p.isVisible('#viewer'));
    await reload(moved);
    console.log('PASS · 0.3 旧库迁移、长按拖动、重开后顺序保留');

    await p.tap('#add');
    const chooser=p.waitForEvent('filechooser');
    await p.tap('#fromAlbum');
    await (await chooser).setFiles({name:'new.png',mimeType:'image/png',buffer:Buffer.from(sample[0])});
    await p.waitForSelector('#wall button[data-id="21"]');
    await reload([21,...moved]);
    await p.tap('#wall button[data-id="19"]');
    await p.waitForSelector('#original');
    await p.tap('#remove');await p.tap('#yes');
    await p.waitForSelector('#wall button[data-id="19"]',{state:'detached'});
    const final=[21,...moved.filter(n=>n!==19)];
    await reload(final);
    await p.tap('#wall button[data-id="20"]');
    await p.waitForSelector('#original');
    assert.equal(await p.innerText('#position'),'4 / 19');
    const stored=await p.evaluate(async()=>{
      const blob=await read('photos',activeId),cover=await read('covers',activeId);
      const bytes=async b=>Array.from(new Uint8Array(await b.arrayBuffer()));
      return [activeId,await bytes(blob),await bytes(cover.thumb),cover.pose];
    });
    assert.deepEqual(stored,[20,...sample,{x:.4,y:.6,z:2}]);
    await p.tap('#back');
    // Hold near the lower edge until the wall scrolls to the final row.
    await touch('touchStart',x,y);
    await p.waitForTimeout(600);
    await touch('touchMove',x,770);
    await p.waitForFunction(()=>scrollY>500 && scrollY+innerHeight>=document.documentElement.scrollHeight-1);
    await touch('touchEnd');
    const edge=[...final.slice(1),final[0]];
    assert.deepEqual(await order(),edge);
    await p.evaluate(()=>window.scrollTo(0,0));
    await reload(edge);
    console.log('PASS · 长按拖至底部，自动跨屏滚动，移到末尾后重开保留');
    await touch('touchStart',x,605);
    for(let i=1;i<=6;i++)await touch('touchMove',x,605-i*55);
    await touch('touchEnd');
    await p.waitForFunction(()=>scrollY>90);
    assert.deepEqual(await order(),edge);
    assert.ok(!await p.isVisible('#viewer'));
    assert.deepEqual(errors,[]);
    console.log('PASS · 导入、移除、原图与封面不变、单击看图、正常上滑');
  }finally{await browser.close();}
})().catch(e=>{console.error(e);process.exitCode=1;});

from pathlib import Path
from playwright.sync_api import sync_playwright
import subprocess, threading, http.server, functools, base64, shutil, json, sys
root=Path(__file__).resolve().parent
server=http.server.ThreadingHTTPServer(('127.0.0.1',0),functools.partial(http.server.SimpleHTTPRequestHandler,directory=str(root)))
threading.Thread(target=server.serve_forever,daemon=True).start()
cmd=['ffmpeg','-y','-v','error','-f','image2pipe','-vcodec','png','-r','30','-i','-','-vf','scale=840:1260:flags=lanczos','-c:v','libx264','-pix_fmt','yuv420p','-crf','19','-movflags','+faststart',str(root/'fallen-angel.mp4')]
with sync_playwright() as p:
    executable=shutil.which('chromium');browser=p.chromium.launch(executable_path=executable,args=['--no-sandbox']) if executable else p.chromium.launch(args=['--no-sandbox'])
    page=browser.new_page(viewport={'width':440,'height':690},device_scale_factor=1)
    assets={p.stem:'data:image/png;base64,'+base64.b64encode(p.read_bytes()).decode() for p in (root/'assets').glob('*.png')}
    html=(root/'index.html').read_text().replace('<script src="card.js"></script>','')
    page.set_content(html)
    page.evaluate('(a)=>window.assetData=a',assets)
    js=(root/'card.js').read_text().replace("i.src='assets/'+n+'.png'","i.src=window.assetData[n]").replace("manual=new URLSearchParams(location.search).has('render')","manual=true")
    page.add_script_tag(content=js);page.wait_for_function('window.cardReady === true')
    if '--preview' in sys.argv:
        for i,t in enumerate([.7,1.7,3.1,4.1,4.4,5,7]):
            (root/f'preview-{i:03d}.png').write_bytes(base64.b64decode(page.evaluate('(t)=>{window.renderFrame(t);return document.querySelector("canvas").toDataURL("image/png").split(",")[1]}',t)))
        browser.close();server.shutdown();sys.exit(0)
    encoder=subprocess.Popen(cmd,stdin=subprocess.PIPE)
    for i in range(round(page.evaluate('window.cardDuration')*30)):
        frame=base64.b64decode(page.evaluate('(t)=>{window.renderFrame(t);return document.querySelector("canvas").toDataURL("image/png").split(",")[1]}',i/30));encoder.stdin.write(frame)
        if i in [15,54,94,120,128,150,210]: (root/f'preview-{i:03d}.png').write_bytes(frame)
    encoder.stdin.close();assert encoder.wait()==0;browser.close()
server.shutdown()

# Tạo lại 5-trang.html từ index.html. Chạy: python ghep-5-trang.py
import json, pathlib
here = pathlib.Path(__file__).parent
app = (here / "index.html").read_text(encoding="utf-8")
end = "draw();\n</script>"
assert app.count(end) == 1
app = app.replace(end, "page='@@PAGE@@';draw();\n</script>")
src = json.dumps(app, ensure_ascii=False).replace("</", "<\\/").replace("<!--", "<\\!--")
html = """<!DOCTYPE html>
<html lang="vi"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>5 trang cạnh nhau</title>
<style>
body{margin:0;background:#D3E3FA;color:#141A24;font-family:"Be Vietnam Pro",Roboto,"Segoe UI",sans-serif;height:100vh;box-sizing:border-box;display:flex;align-items:center;overflow-x:auto}
#r{display:flex;gap:var(--g);padding:var(--g);margin:auto}
figure{margin:0}figcaption{text-align:center;font-weight:600;font-size:14px;margin-bottom:8px;white-space:nowrap}
.f{width:calc(390px*var(--s));height:calc(844px*var(--s));border-radius:calc(36px*var(--s));overflow:hidden}
iframe{width:390px;height:844px;border:0;display:block;transform:scale(var(--s));transform-origin:0 0}
</style></head><body><div id="r"></div>
<script>
const SRC=@@SRC@@;
const PAGES=[['home','1. Trang chủ'],['daily','2. Báo cáo 22h'],['bank','3. Ngân hàng'],['cal','4. Lịch'],['news','5. Tin tức']];
for(const [k,n] of PAGES){const g=document.createElement('figure'),c=document.createElement('figcaption'),d=document.createElement('div'),i=document.createElement('iframe');
 c.textContent=n;d.className='f';i.title=n;i.srcdoc=SRC.replace('@@PAGE@@',()=>k);d.append(i);g.append(c,d);document.getElementById('r').append(g)}
function fit(){const w=innerWidth,g=Math.max(8,Math.min(24,w*.012)),s=Math.max(.25,Math.min(1,(w-g*6)/1950,(innerHeight-g*2-34)/844));
 document.body.style.setProperty('--g',g+'px');document.body.style.setProperty('--s',s)}
addEventListener('resize',fit);fit();
</script></body></html>
"""
(here / "5-trang.html").write_text(html.replace("@@SRC@@", src, 1), encoding="utf-8", newline="\n")
print("ok")

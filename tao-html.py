"""Tạo Dung-Loser.html: cả app trong một file, mở bằng trình duyệt, không cần cài.
Nguồn vẫn là app/assets/index.html. Sửa ở đó rồi chạy lại: python tao-html.py"""
import os
R = os.path.dirname(os.path.abspath(__file__))
rd = lambda p: open(os.path.join(R, p), encoding="utf-8").read()
s, parser = rd("app/assets/index.html"), rd("app/assets/bank-parser.js")
assert "</script" not in parser

def rep(a, b):
    global s
    assert s.count(a) == 1, (s.count(a), a[:90])
    s = s.replace(a, b)
def cut(a, z, b):
    """Thay đoạn từ a đến hết z"""
    global s
    assert s.count(a) == 1, (s.count(a), a[:90])
    i = s.index(a); j = s.index(z, i) + len(z)
    s = s[:i] + b + s[j:]

rep('<script src="bank-parser.js"></script>', "<script>\n" + parser + "\n</script>")
rep("</head>", "<style>.card:has(>[data-act=fltoggle]),.card:has(>*>[data-act=fltoggle]){display:none}</style>\n</head>")

# Phần nối với máy: thay Android bằng khả năng của trình duyệt
cut(":{load:()=>localStorage.getItem('state')||''", "push(t+' | '+x)}};", r""":(()=>{let plan=[],from=Date.now();
  const can=()=>'Notification'in window&&Notification.permission==='granted',
    tell=(t,x)=>{toast(t+': '+x);if(can())try{new Notification(t,{body:x,silent:true})}catch(e){}};
  setInterval(()=>{const n=Date.now();plan.filter(x=>x.at>from&&x.at<=n).forEach(x=>tell(x.n,x.x));from=n},15000);
  return{load:()=>{try{return localStorage.getItem('state')||''}catch(e){return''}},
  save:(j,p)=>{plan=JSON.parse(p);try{localStorage.setItem('state',j)}catch(e){toast('Trình duyệt không cho lưu dữ liệu. Hãy sao lưu ra file ngay')}},
  inbox:()=>[],
  fetch:(u,r)=>{const c=new AbortController(),t=setTimeout(()=>c.abort(),15000);fetch(u,{signal:c.signal,credentials:'omit',referrerPolicy:'no-referrer'}).then(x=>x.ok?x.text():null).catch(()=>null).then(x=>{clearTimeout(t);onNews(r,x&&x.replace(/^\ufeff/,'').trim())})},
  pic:(u,r)=>setTimeout(()=>onPic(r,null)),
  open:u=>window.open(u,'_blank','noopener'),
  perms:()=>({notify:can()}),
  ask:k=>{if(k!=='notify')return;if(!('Notification'in window))return toast('Trình duyệt này không có thông báo');Notification.requestPermission().then(x=>{toast(x==='granted'?'Đã bật thông báo':'Trình duyệt đang chặn thông báo');draw()})},
  bubble(){},closeMini(){},dark(){},widget(){},pin(){},testAlarm(){},
  saveFile:(n,t,x)=>{const a=document.createElement('a');a.href=URL.createObjectURL(new Blob([x],{type:t}));a.download=n;a.click();setTimeout(()=>URL.revokeObjectURL(a.href),5000);toast('Đã tải về '+n)},
  pickFile:()=>{const i=document.createElement('input');i.type='file';i.accept='.json,application/json';i.onchange=()=>i.files[0]?.text().then(onRestore);i.click()},
  listen:()=>{const K=window.SpeechRecognition||window.webkitSpeechRecognition;if(!K)return toast('Trình duyệt này không nghe được giọng nói');const k=new K();k.lang='vi-VN';let ok=0;k.onresult=e=>{ok=1;onVoice(e.results[0][0].transcript)};k.onerror=()=>{ok=1;toast('Không nghe được. Kiểm tra quyền mic của trình duyệt')};k.onend=()=>{if(!ok)onVoice('')};k.start();toast('Tôi đang nghe...')},
  setKey:k=>{try{k?localStorage.setItem('gemini',k):localStorage.removeItem('gemini')}catch(e){}},
  hasKey:()=>{try{return!!localStorage.getItem('gemini')}catch(e){return false}},
  ai:(b,r)=>fetch('https://generativelanguage.googleapis.com/v1beta/interactions',{method:'POST',credentials:'omit',referrerPolicy:'no-referrer',redirect:'error',headers:{'Content-Type':'application/json','x-goog-api-key':localStorage.getItem('gemini')},body:b}).then(async x=>x.status+'\n'+await x.text()).catch(()=>null).then(t=>onAi(r,t)),
  notify:tell}})();
/* Mở hai tab cùng lúc: tab đang xem luôn đọc lại dữ liệu mới nhất */
document.addEventListener('visibilitychange',()=>document.hidden?onPauseApp():onResumeApp());""")

# Những chỗ nói về việc chỉ APK mới làm được
rep("Lịch hẹn sẽ không báo, không rung. Bấm để bật", "Bấm để bật. Chỉ báo khi trang này đang mở")
cut("<h2>Quyền trên điện thoại</h2>", "<h2>Dữ liệu</h2>", """<h2>Bản mở bằng trình duyệt</h2><div class="card">${row('notify','Hiện thông báo','Chỉ báo khi trang này đang mở')}</div><p class="sub" style="margin:10px 2px">Dữ liệu nằm trong trình duyệt này, tách riêng với app trên điện thoại. Xóa dữ liệu trình duyệt là mất, nên hãy sao lưu đều. Muốn chuyển qua lại: Sao lưu ra file ở bên này, Khôi phục từ file ở bên kia. Đọc tin ngân hàng, rung, icon nổi và widget chỉ có ở bản cài trên điện thoại.</p>
  <h2>Dữ liệu</h2>""")
rep("App chỉ hiện thông báo và rung, không kêu chuông. Từ 23:00 đến 7:00, nhắc mỗi giờ không rung, đúng giờ hẹn vẫn rung.", "Bản trình duyệt chỉ nhắc khi trang này đang mở.")
rep("App gửi báo cáo này lúc 22:00 mỗi ngày.", "Bản trình duyệt không tự gửi báo cáo, ngài mở trang này để xem.")
rep("Báo cáo tự gửi lúc 22:00. Muốn xem sớm, bấm", "Bản trình duyệt không tự gửi báo cáo. Muốn xem, bấm")
cut("${pm.listen?'':`<button class=\"warn\"", "</button>`:''}${owner", "<p class=\"sub\" style=\"margin:0 2px 12px\">Trình duyệt không đọc được tin ngân hàng. Ngài bấm vào từng ngân hàng để sửa số dư, hoặc dùng nút + để ghi giao dịch.</p>${owner")
rep("Khi ngân hàng gửi thông báo, giao dịch sẽ hiện ở đây.", "Chỉ bản cài trên điện thoại mới tự ghi từ tin ngân hàng.")
rep("Không tải được tin. Kiểm tra mạng rồi thử lại.", "Các báo này không cho trình duyệt đọc tin. Xem tin ở bản cài trên điện thoại.")
rep("Chưa có tin. Kiểm tra mạng rồi mở lại app.", "Trình duyệt chưa đọc được tin. Xem tin đầy đủ ở bản cài trên điện thoại.")
open(os.path.join(R, "Dung-Loser.html"), "w", encoding="utf-8", newline="\n").write(s)
print("Xong: Dung-Loser.html", len(s.encode()) // 1024, "KB")

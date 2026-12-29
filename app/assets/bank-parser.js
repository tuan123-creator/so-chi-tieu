// Đọc tin biến động số dư. Mẫu câu là dữ liệu (chuỗi regex) để sau này sửa được ngay trong app.
const BANK_PATTERNS = [
  {
    bank: 'MB Bank',
    // TK 11xxx222|GD: -70,000VND 28/12/26 17:15 |SD: 239,481VND|ND: ...
    re: 'TK\\s*(?<acc>[\\dxX*]+)\\s*\\|\\s*GD:\\s*(?<sign>[+-])\\s*(?<amount>[\\d,.]+)\\s*VND\\s+(?<date>\\d{1,2}/\\d{1,2}/\\d{2,4})\\s+(?<time>\\d{1,2}:\\d{2})(?:\\s*\\|\\s*SD:\\s*(?<balance>[\\d,.]+)\\s*VND)?(?:\\s*\\|\\s*ND:\\s*(?<desc>.*))?',
  },
  {
    bank: 'Timo',
    // Tài khoản Spend Account vừa tăng 1.400.000 VND vào 25/12/2026 20:47. Số dư hiện tại: 5.639.578 VND. Mô tả: ...
    re: 'Tài khoản\\s+(?<acc>.+?)\\s+vừa\\s+(?<sign>tăng|giảm)\\s+(?<amount>[\\d,.]+)\\s*VND\\s+vào\\s+(?<date>\\d{1,2}/\\d{1,2}/\\d{2,4})\\s+(?<time>\\d{1,2}:\\d{2})(?:\\.\\s*Số dư hiện tại:\\s*(?<balance>[\\d,.]+)\\s*VND)?(?:\\.?\\s*Mô tả:\\s*(?<desc>.*?)(?=\\.?\\s*Cảm ơn Quý khách|$))?',
  },
];

const plain = s => s.normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/g, 'd').replace(/Đ/g, 'D').toUpperCase();
const toInt = s => (s ? Number(s.replace(/\D/g, '')) : null);

// ownerName: tên chủ tài khoản, nhập trong cài đặt app, dùng để nhận ra tiền tự chuyển giữa các ví.
function parseBank(raw, ownerName = '', patterns = BANK_PATTERNS) {
  const text = raw.normalize('NFC').replace(/\s+/g, ' ').trim();
  if (/\bOTP\b|mã xác (thực|nhận)/i.test(text)) return null;
  for (const p of patterns) {
    const m = text.match(new RegExp(p.re, 'i'));
    if (!m) continue;
    const g = m.groups;
    const [d, mo, y] = g.date.split('/');
    const amount = toInt(g.amount);
    if (!amount) return null;
    const desc = (g.desc || '').trim().replace(/\.$/, '');
    const owner = plain(ownerName).trim();
    return {
      bank: p.bank,
      account: g.acc,
      direction: /^(\+|tăng)$/i.test(g.sign) ? 'in' : 'out',
      amount,
      balance: toInt(g.balance),
      date: `${y.length === 2 ? '20' + y : y}-${mo.padStart(2, '0')}-${d.padStart(2, '0')}`,
      time: g.time.padStart(5, '0'),
      desc,
      ownTransfer: !!owner && plain(desc).includes(owner),
      // Khóa để nhớ danh mục cho lần sau: số tài khoản nhận, nếu tin có ghi
      payee: (desc.match(/STK\s*(\d{6,})/i) || [])[1] || null,
    };
  }
  return null;
}

// Ngân hàng tự thêm: chưa biết mẫu câu nên chỉ tìm số tiền có dấu + hoặc -, và số dư nếu có. Giờ lấy theo lúc nhận tin.
function parseAny(raw, ts, ownerName = '') {
  const text = raw.normalize('NFC').replace(/\s+/g, ' ').trim(), p = plain(text);
  if (/\bOTP\b|MA XAC (THUC|NHAN)/.test(p)) return null;
  const m = p.match(/([+-])\s*(?:VND)?\s*(\d{1,3}(?:[.,]\d{3})+)/), amount = m && toInt(m[2]);
  if (!amount) return null;
  const b = p.match(/(?:\bSD|\bSO DU)[A-Z ]{0,20}:?\s*(?:VND)?\s*(\d{1,3}(?:[.,]\d{3})+|0(?![\d.,]))/), n = p.match(/\b(?:ND|NOI DUNG|MO TA)\s*:\s*/);
  const d = new Date(ts), z = x => String(x).padStart(2, '0'), desc = n ? text.slice(n.index + n[0].length).replace(/\.$/, '') : '', owner = plain(ownerName).trim();
  return { direction: m[1] === '+' ? 'in' : 'out', amount, balance: b ? Number(b[1].replace(/\D/g, '')) : null,
    date: `${d.getFullYear()}-${z(d.getMonth() + 1)}-${z(d.getDate())}`, time: `${z(d.getHours())}:${z(d.getMinutes())}`, desc,
    ownTransfer: !!owner && plain(desc).includes(owner), payee: null };
}

if (typeof module !== 'undefined') module.exports = { parseBank, parseAny, BANK_PATTERNS };

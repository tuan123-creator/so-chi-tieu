// Chạy: node bank-parser.test.js. Cách viết lấy theo tin thật, tên và số đã thay bằng dữ liệu bịa.
const assert = require('assert');
const { parseBank } = require('./bank-parser.js');
const has = (r, want) => { for (const k in want) assert.deepStrictEqual(r[k], want[k], k); };

has(parseBank('Thông báo biến động số dư\nTK 11xxx222|GD: -70,000VND 28/12/26\n17:15 |SD: 239,481VND|ND: Q00000abcd\nAPPMI0000001 1 TT STK 10000000001'),
  { bank: 'MB Bank', direction: 'out', amount: 70000, balance: 239481, date: '2026-12-28', time: '17:15', payee: '10000000001', ownTransfer: false });

const timo = (verb, desc) => `NGUYEN VAN A thân mến,\n\nTài khoản Spend Account vừa\n${verb} 1.400.000 VND vào\n25/12/2026 20:47. Số dư hiện tại:\n5.639.578 VND.\n\nMô tả: ${desc}.\n\nCảm ơn Quý khách đã sử dụng dịch vụ Timo Digital Bank by BVBank!`;
has(parseBank(timo('tăng', 'NGUYEN VAN A\nchuyen tien'), 'Nguyễn Văn A'),
  { bank: 'Timo', account: 'Spend Account', direction: 'in', amount: 1400000, balance: 5639578, date: '2026-12-25', time: '20:47', desc: 'NGUYEN VAN A chuyen tien', ownTransfer: true });
has(parseBank(timo('tăng', 'TRAN THI B chuyen tien'), 'Nguyễn Văn A'), { ownTransfer: false });

// Hai chiều còn lại là suy đoán từ mẫu đã có, chưa đối chiếu với tin thật
has(parseBank('TK 11xxx222|GD: +500,000VND 28/12/26 09:05 |SD: 739,481VND|ND: luong'), { direction: 'in', amount: 500000 });
has(parseBank(timo('giảm', 'mua hang')), { direction: 'out', desc: 'mua hang' });

// Thông báo Gmail bị cắt ngắn trước phần số dư
has(parseBank('Tài khoản Spend Account vừa tăng 1.400.000 VND vào 25/12/2026 20:47. Số dư hi'), { amount: 1400000, balance: null });

has(parseBank('TK 11xxx222|GD: -70,000VND 28/12/26 17:15 |SD: 239,4'), { amount: 70000, balance: null });

assert.strictEqual(parseBank('Ma OTP cua ban la 123456. TK 11xxx222|GD: -70,000VND 28/12/26 17:15 |SD: 1VND'), null);
assert.strictEqual(parseBank('Tối nay đi ăn không? Tao trả 70,000VND'), null);
console.log('Tất cả phép thử đều đạt');

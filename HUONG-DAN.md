# Hướng dẫn cài và dùng

App chạy riêng trên điện thoại, dữ liệu nằm trong máy. Không cần Claude, không cần tài khoản, không có phí. Mạng chỉ dùng để tải tin tức lúc mở app.

## Cài lần đầu

1. Chép `Dung-Loser-1.4.apk` sang điện thoại (cáp USB, Drive hoặc Zalo gửi cho chính mình) rồi bấm vào file.
2. Android hỏi "cài ứng dụng không rõ nguồn gốc" thì cho phép. Play Protect có thể cảnh báo vì app không ở trên cửa hàng.
3. Mở app, vào **Ví, quỹ > Cài đặt và sao lưu**:
   - Nhập tên chủ tài khoản, bấm từng dòng số dư để nhập rồi bấm **Lưu số dư**.
   - Bật lần lượt 5 quyền trong mục **Quyền trên điện thoại**.
4. Nếu Android báo "Cài đặt bị hạn chế" khi bật đọc thông báo hoặc icon nổi: vào **Cài đặt điện thoại > Ứng dụng > Đừng Loser**, bấm dấu ba chấm ở góc trên, chọn **Cho phép cài đặt bị hạn chế**, rồi bật lại.
5. Máy Xiaomi, Oppo, Vivo, Realme: bật thêm **Tự khởi chạy** cho app, nếu không máy có thể chặn nhắc hẹn.
6. Nếu hay dùng **Không làm phiền**: vào cài đặt chế độ đó và thêm Đừng Loser vào danh sách ngoại lệ.

## Để app đọc được số dư

- **MB Bank:** bật thông báo biến động số dư trong app MB.
- **Timo:** app đọc email Timo qua thông báo của Gmail. Trong Gmail, đặt thông báo là **Tất cả**, không phải chỉ thư quan trọng.
- Tin có đúng mẫu nhưng đến từ app khác sẽ nằm ở mục chờ xác nhận và không làm đổi số dư.

## Gọi nhanh trợ lý

Kéo bảng cài đặt nhanh xuống, bấm bút chì và thêm ô **Trợ lý nổi**. Bấm icon 1 lần để mở chat, 2 lần để ẩn hẳn.

## Sao lưu

Dữ liệu chỉ có trong máy: **mất máy hoặc gỡ app là mất hết**. Mỗi tuần vào Cài đặt, bấm **Sao lưu ra file** và cất lên Drive. File này không có mật khẩu, đừng gửi cho người khác.

## Khi cần sửa mà không có Claude

- Báo đổi link RSS: Cài đặt > **Nguồn tin tức**.
- Ngân hàng đổi cách viết tin: Cài đặt > **Mẫu tin ngân hàng**, dán tin thật vào ô thử trước khi lưu.
- Sửa sâu hơn (bất kỳ lập trình viên Android nào cũng làm được):
  - `app/assets/index.html`: toàn bộ giao diện và cách tính.
  - `app/src/`: phần Android (nhắc hẹn, đọc thông báo, icon nổi).
  - Tăng `$code` và `$name` trong `dong-goi.ps1`, rồi chạy `powershell -ExecutionPolicy Bypass -File dong-goi.ps1`.
  - Thiếu thư mục `tools` thì chạy `tai-cong-cu.ps1` trước.

## Giữ kỹ thư mục `khoa-ky`

Đây là khóa ký của app. Mất nó thì không cập nhật đè lên bản đang cài được, phải gỡ ra cài lại. Chép một bản sang chỗ khác và không gửi cho ai.

## Bản mở bằng trình duyệt

Tải `Dung-Loser.html` rồi mở bằng Chrome, không cần cài. Dữ liệu nằm trong trình duyệt đó, hãy sao lưu đều. Bản này không đọc tin ngân hàng, không rung và không có widget; nhắc hẹn chỉ hiện khi trang đang mở; nhiều báo chặn trình duyệt nên thiếu tin. Sửa app xong thì chạy `python tao-html.py` để tạo lại file.

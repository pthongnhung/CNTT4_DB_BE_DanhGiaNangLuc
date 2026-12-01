# Bài làm CinemaBox – Database + Backend

Họ tên: Phạm Thị Hồng Nhung
Mã sinh viên:
Lớp: CNTT4

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [ ] I1  - [ ] I2  - [ ] I3  - [ ] Endpoint GET /api/movies/{id}/showtimes
- [ ] F1  - [ ] F2  - [ ] F3  - [ ] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có):

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Dùng khoá bi quan (pessimistic lock) trên dòng suất chiếu: `ShowtimeRepository.findByIdForUpdate` (`SELECT ... FOR UPDATE`) bên trong một `@Transactional`. Các request vào cùng một suất xếp hàng tuần tự; mỗi request kiểm tra ghế, thanh toán, trừ ghế rồi mới nhả khoá khi commit nên không có chuyện hai request cùng đọc "còn 1 ghế". Khoá chỉ có tác dụng với request cùng suất, các suất khác vẫn chạy song song. Chọn cách này thay vì "trừ ghế trước rồi thanh toán sau" vì cách đó giữ chỗ tạm thời: request thanh toán lỗi sẽ khiến request hợp lệ khác bị 409 nhầm. Kiểm chứng bằng các test đồng thời trong `BookingApiTest` (30 request cho 20 ghế, hai suất cùng lúc, lẫn request thanh toán lỗi) và ràng buộc `CHECK (available_seats >= 0)` làm lớp chốt cuối ở CSDL.

### Cách bạn hoàn tác khi thanh toán lỗi

`BookingService.create` là một transaction. Thứ tự: khoá suất, kiểm tra ghế, gọi `paymentGateway.charge`, rồi mới trừ ghế và lưu vé. `PaymentFailedException` là RuntimeException nên transaction rollback, ghế không bị trừ và không có dòng bookings nào được lưu; `GlobalExceptionHandler` trả 402 PAYMENT_FAILED. Nếu có lỗi sau bước trừ ghế (ví dụ lỗi khi lưu vé) thì rollback cũng hoàn tác luôn việc trừ ghế.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

`BookingApiTest` (mỗi test dùng context và CSDL H2 mới nhờ `@DirtiesContext`):
- `datVeHopLe_truGheVaTinhDungTien`: 201, đúng body, tổng tiền 160.000, trừ 2 ghế.
- `khachGold_giam5PhanTram`: khách GOLD trả 152.000.
- `duLieuSai_400_vaKhongDoiDuLieu`: quantity 0, 6, -1, thiếu trường, JSON hỏng đều 400 và ghế không đổi.
- `khachHoacSuatKhongTonTai_404`: khách hoặc suất không có thì 404.
- `datDungBangSoGheConLai_roiHetGhe409`: đặt vừa đủ ghế thì được, vượt thì 409 NOT_ENOUGH_SEATS và không phát sinh vé.
- `datNhieuHonSoGheConLai_409_khongDoiDuLieu`: đặt quá số ghế còn lại, và suất 0 ghế, đều 409.
- `thanhToanBiTuChoi_402_vaDuLieuDuocHoanTac`: 402 PAYMENT_FAILED, ghế giữ nguyên, không có vé CONFIRMED hay dòng bookings mới.
- `huyVe_traGhe_roiHuyLai409_veKhongTonTai404`: huỷ trả ghế, huỷ lại 409 INVALID_STATE, vé không có 404.
- `csdlTuChanGheAm`: UPDATE ghế = -1 bị CSDL từ chối.
- `dongThoi_khongBanVuotGhe`: 30 request cùng lúc cho 20 ghế: đúng 20 thành công, 10 bị 409, ghế về 0.
- `dongThoi_lanThanhToanLoi_duLieuVaMaTraVeDung`: lẫn 10 request bị từ chối (402) và 20 request hợp lệ: không có 409 nhầm, ghế ban đầu = ghế còn lại + vé CONFIRMED mới, vé CONFIRMED đều có payment_ref.
- `dongThoi_haiSuatChieu_khongSuatNaoBanVuot`: hai suất cùng lúc, không suất nào bán vượt.

`CustomerApiTest`: tạo hợp lệ (201, mặc định STANDARD, đọc lại được), dữ liệu sai (400, details đủ 4 trường), email trùng 409, JSON hỏng 400, id không tồn tại 404, phân trang/lọc/trang vượt quá, tham số sai 400.

### Nhật ký dùng AI

> Điền lại cho đúng với những gì bạn THỰC SỰ hỏi và làm ở Pha 2. Bảng dưới là mẫu; hãy sửa theo thực tế và ghi cách bạn kiểm chứng.

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Cách chống bán vượt ghế khi đặt vé đồng thời | Khoá bi quan `FOR UPDATE` trên suất chiếu, hoặc `UPDATE ... WHERE available_seats >= ?` rồi thanh toán, hoặc optimistic lock + retry | Giữ khoá bi quan vì đơn giản và không giữ chỗ tạm. Bỏ cách trừ ghế trước vì thanh toán lỗi sẽ gây 409 nhầm. Kiểm chứng bằng test đồng thời 30 request / 20 ghế. |
| 2 | Review SQL I1–I3, F1–F3 của tôi | Chỉ ra lỗi dấu phẩy thừa, so sánh age_rating với số, thiếu cột full_name, thiếu UNIQUE/NOT NULL ở refunds, F2/F3 dùng LEFT JOIN và cột không tồn tại | Sửa hết. Chạy lại từng câu trong H2 Console để so với dữ liệu mẫu. |
| 3 | Sinh test cho API đặt vé | Bộ test ở trên | Giữ, sửa số liệu theo data.sql mẫu; chạy `./gradlew test` để xác nhận xanh. |

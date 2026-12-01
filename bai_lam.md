# Bài làm CinemaBox – Database + Backend

Họ tên:Mai Van Huy
Mã sinh viên:B24DTCN231
Lớp:CNTT1

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [ x] I1  - [x ] I2  - [ x] I3  - [ ] Endpoint GET /api/rooms/{id}
- [ x] F1  - [x ] F2  - [ ] F3  - [ ] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có):

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Em sử dụng **khóa bi quan (Pessimistic Write Lock)** bằng `entityManager.find(Showtime.class, showtimeId, LockModeType.PESSIMISTIC_WRITE)` bên trong `@Transactional` của `BookingService.createBooking`, kết hợp với ràng buộc `CHECK (available_seats >= 0)` ở mức cơ sở dữ liệu trong `schema.sql`. Khi nhiều request đặt cùng một suất chiếu đồng thời, các giao dịch được tuần tự hóa theo hàng suất chiếu đó nên luôn đọc được `available_seats` mới nhất, không bao giờ bán vượt số ghế còn trống và cũng không từ chối nhầm khi ghế vẫn còn. Cách này đã được kiểm chứng bằng test đồng thời 14 luồng (`datVeDongThoiLanThanhToanLoi` trong `BookingApiTest`) và chạy toàn bộ bộ test `./gradlew.bat test` xanh.

### Cách bạn hoàn tác khi thanh toán lỗi

Toàn bộ luồng đặt vé trong `BookingService.createBooking` chạy trong một `@Transactional`. Nếu `PaymentGateway.charge(...)` ném `PaymentFailedException` (một `RuntimeException`), Spring tự động rollback toàn bộ transaction nên `available_seats` của suất chiếu giữ nguyên và không có bản ghi `Booking` nào được lưu; đồng thời `GlobalExceptionHandler` bắt `PaymentFailedException` để trả về HTTP `402 PAYMENT_FAILED` theo đúng định dạng `ApiError`.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

Lớp `BookingApiTest` (`src/test/java/vn/rikkei/cinemabox/BookingApiTest.java`):
- `datVeStandardThanhCong`: kiểm tra đặt vé hợp lệ cho khách `STANDARD` trả về `201`, đủ trường, `status = CONFIRMED`, có `paymentRef` và trừ đúng `available_seats`.
- `datVeGoldGiam20PhanTram`: kiểm tra khách `GOLD` được giảm 20% `totalAmount` (làm tròn xuống tới đồng).
- `duLieuSaiTra400ValidationFailed`: kiểm tra `quantity` ngoài khoảng 1–6 trả `400 VALIDATION_FAILED` kèm `details` đúng tên trường.
- `khongTimThayKhachHoacSuatChieuTra404`: kiểm tra `customerId` không tồn tại trả `404 NOT_FOUND`.
- `khongDuGheTra409NotEnoughSeats`: kiểm tra suất chiếu hết ghế trả `409 NOT_ENOUGH_SEATS` và không đổi số ghế.
- `thanhToanBiTuChoiHoanTacDuLieu`: kiểm tra giao dịch > 1.000.000đ bị từ chối trả `402 PAYMENT_FAILED`, `available_seats` và số lượng vé trong DB không thay đổi.
- `huyVeTraLaiGheVaHuyLanHaiTra409InvalidState`: kiểm tra `POST /api/bookings/{id}/cancel` chuyển vé sang `CANCELLED`, hoàn lại ghế, và huỷ lần 2 trả `409 INVALID_STATE`.
- `datVeDongThoiLanThanhToanLoi`: kiểm tra 14 luồng gọi `POST /api/bookings` đồng thời (10 luồng hợp lệ vào suất có 8 ghế + 4 luồng thanh toán lỗi), xác minh đúng số mã `201`/`409`/`402`, `available_seats` không âm và khớp tổng vé `CONFIRMED`.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Cách xử lý nhiều request đặt vé cùng lúc để không âm ghế và không từ chối nhầm | Dùng `@Transactional` kết hợp `LockModeType.PESSIMISTIC_WRITE` trên `Showtime` khi đọc và trừ ghế, thêm `CHECK (available_seats >= 0)` trong `schema.sql` | **Giữ** `PESSIMISTIC_WRITE` và `CHECK` constraint; **chỉnh** đặt bước kiểm tra khách hàng trước khi khóa `Showtime` để giảm thời gian giữ khóa khi `customerId` sai. |
| 2 | Cách hoàn tác khi `FakePaymentGateway` ném `PaymentFailedException` | Gọi `paymentGateway.charge(...)` bên trong `@Transactional` để Spring tự rollback khi có `RuntimeException`, bắt lỗi ở `GlobalExceptionHandler` trả `402 PAYMENT_FAILED` | **Giữ** cơ chế rollback của `@Transactional`; **kiểm chứng** bằng test `thanhToanBiTuChoiHoanTacDuLieu` xác nhận `available_seats` và tổng số `bookings` không đổi sau khi trả `402`. |
| 3 | Cách viết test JUnit 5 kiểm tra đặt vé đồng thời lẫn thanh toán lỗi và API huỷ vé | Dùng `ExecutorService` + `CountDownLatch` gọi `MockMvc` đồng thời trên `BookingApiTest`, thêm `@DirtiesContext(AFTER_CLASS)` để không ảnh hưởng `TuKiemTraTest` | **Giữ** cấu trúc `CountDownLatch` để ép các luồng chạy cùng thời điểm; **sửa** dùng trực tiếp dữ liệu mẫu (`showtime` 7 và 14) và đối chiếu số ghế trước/sau để test chạy nhanh và ổn định. |

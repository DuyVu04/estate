# Chính sách Đặt cọc & Giữ chỗ tại ThompBui Estates

## 1. Quy trình giữ chỗ trực tuyến (Reservation)
- Khách hàng đã đăng nhập tài khoản đã xác thực email có thể tạo yêu cầu giữ chỗ (Reservation) cho bất kỳ bất động sản nào đang ở trạng thái **AVAILABLE**.
- Hệ thống ThompBui Estates sử dụng cơ chế khóa phân tán (Distributed Lock) kết hợp kiểm soát đồng thời để đảm bảo tại một thời điểm chỉ có duy nhất một khách hàng giữ chỗ thành công cho một căn nhà.
- Ngay sau khi tạo giữ chỗ, căn bất động sản chuyển sang trạng thái **RESERVED** và đơn giữ chỗ ở trạng thái **ACTIVE**.

## 2. Mức tiền đặt cọc và Cổng thanh toán
- Khách hàng thanh toán tiền đặt cọc trực tuyến an toàn thông qua cổng thanh toán quốc tế **Stripe Checkout**.
- Sau khi thanh toán thành công, hệ thống xác nhận qua Webhook, chuyển trạng thái đơn giữ chỗ sang **DEPOSIT_PAID** và gửi email xác nhận đặt cọc tự động cho khách hàng.

## 3. Thời hạn thanh toán & Tự động hết hạn
- Mỗi phiên giữ chỗ ở trạng thái **ACTIVE** có thời hạn thanh toán quy định (`expiresAt`).
- Nếu quá thời hạn `expiresAt` mà khách hàng chưa hoàn tất thanh toán cọc, hệ thống tự động chuyển đơn sang trạng thái **EXPIRED** và mở lại trạng thái **AVAILABLE** cho bất động sản để khách hàng khác có thể giao dịch.

## 4. Chính sách hủy giữ chỗ và hoàn tiền đặt cọc
- **Trước khi thanh toán cọc (`ACTIVE`)**: Khách hàng có thể chủ động hủy giữ chỗ miễn phí bất kỳ lúc nào, trạng thái chuyển sang **CANCELLED**.
- **Sau khi đã thanh toán cọc (`DEPOSIT_PAID`)**:
  - Trường hợp bất động sản không đúng hiện trạng cam kết hoặc vướng pháp lý từ phía chủ nhà/sàn: ThompBui Estates hoàn trả **100% số tiền đặt cọc** trong vòng 5–7 ngày làm việc.
  - Trường hợp khách hàng tự ý đổi ý không tiếp tục ký Hợp đồng Mua bán đúng hạn mà không có lý do bất khả kháng: Khoản tiền đặt cọc sẽ không được hoàn lại theo thỏa thuận đặt cọc dân sự.
- **Hoàn tất giao dịch (`COMPLETED`)**: Khi hai bên ký kết Hợp đồng Mua bán công chứng, số tiền đặt cọc được khấu trừ trực tiếp vào tổng giá trị thanh toán đợt 1 và bất động sản chuyển sang trạng thái **SOLD**.

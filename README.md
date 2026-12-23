# OKX Kelly Trading Simulator (Android)

Ứng dụng Android native (Kotlin/Jetpack Compose) giúp trader spot trả lời ba câu hỏi trước khi vào lệnh: cặp nào đang có tín hiệu, chiến lược có lợi thế thật sau phí không, và nên vào bao nhiêu tiền. Ứng dụng chỉ đọc dữ liệu công khai của OKX, không gửi lệnh và không cần API key OKX. Đây không phải tư vấn đầu tư.

## Tính năng

- **Quét:** đọc 15 cặp USDT có khối lượng lớn nhất, xếp cặp có tín hiệu lên đầu. Chạm vào một cặp để backtest ngay.
- **Cảnh báo nền:** tự quét khoảng 15 phút một lần và gửi thông báo, mỗi tín hiệu một lần. Cần khung nến từ 15m. Android có thể gửi trễ khi tiết kiệm pin.
- **Kế hoạch lệnh:** giá vào, TP, SL, số tiền, khối lượng, lãi/lỗ sau phí; kèm spread, độ lệch orderbook, funding và trượt giá ước tính từ orderbook.
- **Backtest:** 100 đến 10.000 nến, khung 1m đến 1W, trừ phí và trượt giá hai chiều.
- **Kiểm chứng:** 70% đầu dùng để tính Kelly, 30% sau chỉ để kiểm tra. So với mua và giữ, và so với khi bật/tắt lọc regime.
- **Monte Carlo:** 1.000 kịch bản, mỗi kịch bản 100 lệnh, rút ngẫu nhiên từ các lệnh backtest.
- **Phiên mô phỏng:** chạy tiếp theo nến mới kể cả khi đóng app, rồi so tỷ lệ thắng và lãi mỗi lệnh với backtest. Tham số được chốt lúc bắt đầu, nên vẫn phân tích cặp khác được trong khi phiên chạy.
- **Gemini (tùy chọn):** nhận xét kết quả mô phỏng bằng key cá nhân.

## Quy ước tính toán

- Tín hiệu là RSI 14 (Wilder) cắt lên 30, chỉ biết sau khi nến đóng; lệnh khớp ở giá mở cửa nến kế tiếp.
- TP/SL kiểm tra theo OHLC. Nếu cả hai cùng bị chạm trong một nến, giả định SL xảy ra trước.
- Kelly nhân với `n / (n + 20)`, với `n` là số lệnh, để mẫu nhỏ không tạo ra mức cược lớn.
- Vị thế không vượt quá 100% vốn vì spot không vay.
- Regime dùng Efficiency Ratio 50 nến (xu hướng khi trên 0,3) và độ biến động 50 nến so với 200 nến (mạnh khi trên 1,25 lần). Bộ lọc chỉ cho vào lệnh khi đi ngang và mặc định tắt.
- Phiên mô phỏng dùng cùng luật khớp lệnh với backtest và tính RSI trên khoảng 200 đến 300 nến khởi động. Khi app ngủ hoặc mất mạng, phiên xử lý bù các nến đã lỡ, tối đa khoảng 9.700 nến; vắng lâu hơn thì phiên dừng.
- Khi đóng app, phiên cập nhật khoảng 15 phút một lần. Android có thể làm trễ thông báo, nhưng không làm đổi kết quả.
- Dữ liệu có khoảng trống khiến backtest từ chối kết quả. Lệnh còn mở cuối mẫu không tính vào Kelly.

## Giới hạn quan trọng

- OHLC không cho biết thứ tự giá trong nến. Backtest chưa mô hình hóa thiếu thanh khoản, gap qua SL hay độ trễ đặt lệnh.
- Bật/tắt bộ lọc rồi chọn bên tốt hơn trên phần kiểm chứng cũng là một dạng overfit. Hãy thử lại trên cặp hoặc giai đoạn khác.
- Monte Carlo giả định các lệnh độc lập và tương lai giống mẫu quá khứ.
- Phần kiểm chứng ít lệnh thì chưa kết luận được gì. Dưới 30 lệnh đóng, ứng dụng có cảnh báo.
- Gemini key được mã hóa khi lưu, nhưng vẫn có thể bị trích xuất từ thiết bị. Chỉ dùng key cá nhân có quota và thu hồi được.

## Build

Yêu cầu JDK 21 và Android SDK Platform 36. Gradle Wrapper khóa Gradle 9.9.0 kèm checksum phân phối. Tại thư mục gốc chạy:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

APK debug nằm tại `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions chạy unit tests, lint và build APK debug khi push/pull request vào `main`; tải artifact từ tab Actions. Artifact CI là debug APK, không phải bản release đã ký để phát hành.

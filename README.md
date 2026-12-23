# OKX Kelly Trading Simulator (Android)

Ứng dụng Android native (Kotlin/Jetpack Compose) giúp trader spot trả lời ba câu hỏi trước khi vào lệnh: cặp nào đang có tín hiệu, chiến lược có lợi thế thật sau phí không, và nên vào bao nhiêu tiền. Ứng dụng chỉ đọc dữ liệu công khai của OKX, không gửi lệnh và không cần API key OKX. Đây không phải tư vấn đầu tư.

## Tính năng

App có bốn tab. Chế độ cơ bản chỉ hiện những gì cần để quyết định; Chế độ nâng cao mở thêm phí, bộ lọc, số nến và thống kê.

- **Phân tích:** chọn cặp bằng ô tìm kiếm, chọn một trong bốn chiến lược và một mức rủi ro có sẵn (Thận trọng, Cân bằng, Mạo hiểm), rồi backtest 100 đến 10.000 nến, khung 1m đến 1W, trừ phí và trượt giá hai chiều.
  - Kết luận một dòng: đáng chạy mô phỏng, chưa đủ dữ liệu, hoặc nên tránh, kèm lý do.
  - Biểu đồ nến đánh dấu điểm vào, điểm ra, vùng TP và SL của từng lệnh, kèm đường chỉ báo của chiến lược.
  - Bảng so sánh cả bốn chiến lược trên cùng dữ liệu, phí và TP/SL.
  - Tùy chọn trailing stop và thoát lệnh sau một số nến; máy tính Kelly riêng; biểu đồ vốn của phần kiểm chứng.
  - Thử cùng thông số trên 8 cặp khác, và thử 25 cặp TP/SL xếp hạng theo 70% dữ liệu đầu.
  - Kế hoạch lệnh: giá vào, TP, SL, số tiền, khối lượng (có nút sao chép), spread, độ lệch orderbook, funding và trượt giá ước tính.
  - Kiểm chứng: 70% đầu dùng để tính Kelly, 30% sau chỉ để kiểm tra; so với mua và giữ; Monte Carlo 1.000 kịch bản.
- **Quét:** đọc 15 cặp USDT giao dịch nhiều nhất hoặc danh sách theo dõi của bạn, xếp cặp có tín hiệu lên đầu.
- **Mô phỏng:** chạy tối đa 10 phiên cùng lúc, tiếp tục cả khi đóng app, giữ lại 50 phiên đã dừng. Tham số được chốt lúc bắt đầu và dùng lại được cho lần sau; có thể tự dừng khi lỗ 5% đến 30%. Ghi chú cho từng phiên. Xuất CSV hoặc chia sẻ ảnh kết quả. Gemini có thể nhận xét phiên nếu bạn nhập key cá nhân.
- **Cảnh báo:** tín hiệu mua (khung từ 15m), mức giá (một lần hoặc báo lại), và báo cáo tuần. Có thể tắt tiếng từ 22:00 đến 7:00. Chạm thông báo để mở đúng cặp hoặc phiên.
- **Sao lưu** thông số, phiên và cảnh báo giá ra file JSON để chuyển máy (không gồm Gemini key).
- **Widget** màn hình chính, lối tắt khi giữ icon, giao diện sáng/tối, và giải thích thuật ngữ khi chạm vào nhãn có ⓘ.

## Quy ước tính toán

- Bốn chiến lược: RSI 14 (Wilder) cắt lên 30; giá cắt lên lại dải Bollinger dưới; EMA 12 cắt lên EMA 26; giá đóng cửa vượt đỉnh 20 nến trước. Tín hiệu chỉ biết sau khi nến đóng; lệnh khớp ở giá mở cửa nến kế tiếp.
- TP/SL kiểm tra theo OHLC. Nếu cả hai cùng bị chạm trong một nến, giả định SL xảy ra trước. Trailing stop chỉ dựa trên đỉnh của các nến trước, không dùng đỉnh của chính nến đang xét.
- Kelly nhân với `n / (n + 20)`, với `n` là số lệnh, để mẫu nhỏ không tạo ra mức cược lớn.
- Vị thế không vượt quá 100% vốn vì spot không vay.
- Regime dùng Efficiency Ratio 50 nến (xu hướng khi trên 0,3) và độ biến động 50 nến so với 200 nến (mạnh khi trên 1,25 lần). Bộ lọc chỉ cho RSI và Bollinger vào lệnh khi đi ngang, chỉ cho EMA và phá đỉnh vào lệnh khi có xu hướng, và mặc định tắt.
- Phiên mô phỏng dùng cùng luật khớp lệnh với backtest và tính chỉ báo trên khoảng 200 đến 300 nến khởi động. Khi app ngủ hoặc mất mạng, phiên xử lý bù các nến đã lỡ, tối đa khoảng 9.700 nến; vắng lâu hơn thì phiên dừng.
- Khi đóng app, phiên cập nhật khoảng 15 phút một lần. Android có thể làm trễ thông báo, nhưng không làm đổi kết quả.
- Dữ liệu có khoảng trống khiến backtest từ chối kết quả. Lệnh còn mở cuối mẫu không tính vào Kelly.

## Giới hạn quan trọng

- OHLC không cho biết thứ tự giá trong nến. Backtest chưa mô hình hóa thiếu thanh khoản, gap qua SL hay độ trễ đặt lệnh.
- Bật/tắt bộ lọc hoặc đổi chiến lược rồi chọn bên tốt hơn trên phần kiểm chứng cũng là một dạng overfit. Hãy thử lại trên cặp hoặc giai đoạn khác.
- Monte Carlo giả định các lệnh độc lập và tương lai giống mẫu quá khứ.
- Phần kiểm chứng ít lệnh thì chưa kết luận được gì. Dưới 30 lệnh đóng, ứng dụng có cảnh báo.
- Gemini key được mã hóa khi lưu, nhưng vẫn có thể bị trích xuất từ thiết bị. Chỉ dùng key cá nhân có quota và thu hồi được.

## Build

Yêu cầu JDK 21 và Android SDK Platform 36. Gradle Wrapper khóa Gradle 9.9.0 kèm checksum phân phối. Tại thư mục gốc chạy:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

APK debug nằm tại `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions chạy unit tests, lint và build APK debug khi push vào `main` và với mọi pull request; tải artifact từ tab Actions. Artifact CI là debug APK, không phải bản release đã ký để phát hành.

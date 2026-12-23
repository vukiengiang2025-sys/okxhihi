package com.example.okxkelly.ui.components

/** Plain-language explanations behind the "?" next to a figure. */
enum class Term(val title: String, val text: String) {
    KELLY(
        "Kelly",
        "Công thức tính nên liều bao nhiêu phần vốn, dựa trên tỷ lệ thắng và mức lãi/lỗ trong quá khứ. Kelly = 0 nghĩa là không có lợi thế, không nên vào lệnh. App giảm Kelly khi có ít lệnh để tránh cược quá tay."
    ),
    KELLY_MULTIPLIER("Mức Kelly", "Chỉ dùng một phần Kelly để bớt rủi ro. Full Kelly tăng vốn nhanh nhất trên lý thuyết nhưng sụt giảm rất sâu. 0,25x là mức thận trọng."),
    EXPECTANCY("Lãi trung bình mỗi lệnh", "Tổng lãi/lỗ sau phí chia cho số lệnh. Số này phải lớn hơn 0 thì chiến lược mới có ý nghĩa, dù tỷ lệ thắng cao đến đâu."),
    REWARD_RISK("Lãi/lỗ (R:R)", "Lệnh thắng trung bình lãi gấp mấy lần lệnh thua trung bình lỗ. R:R bằng 2 thì chỉ cần thắng hơn 1/3 số lệnh là hòa vốn."),
    VALIDATION("Phần kiểm chứng", "App tính Kelly trên 70% dữ liệu đầu, rồi thử lại trên 30% sau mà chiến lược chưa từng thấy. Lãi ở phần đầu nhưng lỗ ở phần sau thường là do may rủi."),
    DRAWDOWN("Sụt giảm tối đa", "Mức giảm lớn nhất tính từ đỉnh vốn xuống đáy sau đó. Hãy tự hỏi bạn có chịu nổi mức giảm này không."),
    PROFIT_FACTOR("Profit factor", "Tổng lãi chia tổng lỗ. Trên 1 là có lãi, từ 1,5 trở lên là khá tốt nếu có đủ lệnh."),
    REGIME("Regime", "Trạng thái thị trường: đang có xu hướng hay đi ngang, yên tĩnh hay biến động mạnh. Chiến lược bật đáy hợp với đi ngang, chiến lược theo xu hướng thì ngược lại."),
    MONTE_CARLO("Monte Carlo", "Xáo ngẫu nhiên các lệnh cũ thành 1.000 kịch bản để thấy vốn có thể đi xa đến đâu, kể cả khi xui. Kết quả giả định tương lai giống quá khứ."),
    SPREAD("Spread", "Khoảng cách giữa giá mua và giá bán tốt nhất. Spread càng rộng thì vào và ra lệnh càng tốn."),
    SLIPPAGE("Trượt giá", "Chênh lệch giữa giá bạn thấy và giá khớp thật. Lệnh lớn trên cặp ít thanh khoản thì trượt nhiều."),
    IMBALANCE("Lệch orderbook", "So lệnh chờ mua với lệnh chờ bán. Dương là bên mua dày hơn. Con số này đổi từng giây nên chỉ để tham khảo."),
    FUNDING("Funding", "Phí mà bên long và short trả cho nhau trên hợp đồng swap. Funding cao nghĩa là nhiều người đang long bằng đòn bẩy."),
    BUY_AND_HOLD("Mua và giữ", "Kết quả nếu chỉ mua ở đầu kỳ và giữ đến cuối. Chiến lược thua mua và giữ thì nên xem lại có đáng công không."),
    POSITION_SHARE("Vốn dùng mỗi lệnh", "Phần vốn đem mua trong mỗi lệnh. Không vượt quá 100% vì spot không vay.")
}

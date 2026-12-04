import java.time.LocalDateTime;

public record TradeEvent(
        long buyOrderId,
        long sellOrderId,
        String stockCode,
        long price,
        int quantity,
        LocalDateTime timestamp
) {
}
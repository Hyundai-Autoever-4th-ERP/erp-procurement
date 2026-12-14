package erp.procurement.purchaseorder.dto.response;

import erp.procurement.purchaseorder.PurchaseOrderStatusCount;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

// 상태 탭별 건수 (건수가 0인 상태도 0으로 내려준다)
public record StatusCounts(
        @Schema(description = "전체 탭 (모든 상태 합계, 취소 포함)", example = "6")
        long all,
        @Schema(description = "작성 중 (DRAFT)", example = "1")
        long draft,
        @Schema(description = "확정·입고 대기 (CONFIRMED)", example = "2")
        long confirmed,
        @Schema(description = "입고 처리 중 (RECEIVING, 재고 반영 결과 확인 전)", example = "0")
        long receiving,
        @Schema(description = "입고 완료 (RECEIVED)", example = "2")
        long received,
        @Schema(description = "취소 (CANCELLED)", example = "1")
        long cancelled
) {

    // 상태별 건수 쿼리 결과 → 탭별 건수
    public static StatusCounts from(List<PurchaseOrderStatusCount> counts) {
        long draft = 0;
        long confirmed = 0;
        long receiving = 0;
        long received = 0;
        long cancelled = 0;

        for (PurchaseOrderStatusCount count : counts) {
            switch (count.status()) {
                case DRAFT -> draft = count.count();
                case CONFIRMED -> confirmed = count.count();
                case RECEIVING -> receiving = count.count();
                case RECEIVED -> received = count.count();
                case CANCELLED -> cancelled = count.count();
            }
        }

        return new StatusCounts(draft + confirmed + receiving + received + cancelled,
                draft, confirmed, receiving, received, cancelled);
    }
}
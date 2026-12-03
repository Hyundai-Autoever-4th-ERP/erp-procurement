package erp.procurement.purchaseorder.dto.response;

import erp.procurement.purchaseorder.PurchaseOrderStatusCount;

import java.util.List;

// 상태 탭별 건수 (건수가 0인 상태도 0으로 내려준다)
public record StatusCounts(
        long all,
        long draft,
        long confirmed,
        long received,
        long cancelled
) {

    // 상태별 건수 쿼리 결과 → 탭별 건수
    public static StatusCounts from(List<PurchaseOrderStatusCount> counts) {
        long draft = 0;
        long confirmed = 0;
        long received = 0;
        long cancelled = 0;

        for (PurchaseOrderStatusCount count : counts) {
            switch (count.status()) {
                case DRAFT -> draft = count.count();
                case CONFIRMED -> confirmed = count.count();
                case RECEIVED -> received = count.count();
                case CANCELLED -> cancelled = count.count();
            }
        }

        return new StatusCounts(draft + confirmed + received + cancelled, draft, confirmed, received, cancelled);
    }
}
package erp.procurement.purchaseorder.dto.response;

import org.springframework.data.domain.Page;

import java.util.List;

// 구매 발주 목록 응답 (페이지 정보는 공통 PageResponse와 같은 모양 + 상태 탭 건수)
public record PurchaseOrderListResponse(
        List<PurchaseOrderSummaryResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        StatusCounts statusCounts
) {

    public static PurchaseOrderListResponse of(Page<PurchaseOrderSummaryResponse> page, StatusCounts statusCounts) {
        return new PurchaseOrderListResponse(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages(), statusCounts);
    }
}
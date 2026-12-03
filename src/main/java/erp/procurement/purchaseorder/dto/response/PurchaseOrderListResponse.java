package erp.procurement.purchaseorder.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.data.domain.Page;

import java.util.List;

// 구매 발주 목록 응답 (페이지 정보는 공통 PageResponse와 같은 모양 + 상태 탭 건수)
public record PurchaseOrderListResponse(
        @Schema(description = "현재 페이지의 발주 목록")
        List<PurchaseOrderSummaryResponse> content,
        @Schema(description = "현재 페이지 번호 (0부터 시작)", example = "0")
        int page,
        @Schema(description = "한 페이지 크기", example = "20")
        int size,
        @Schema(description = "검색 조건에 맞는 전체 발주 수", example = "6")
        long totalElements,
        @Schema(description = "전체 페이지 수", example = "1")
        int totalPages,
        @Schema(description = "상태 탭별 건수 (status를 뺀 나머지 검색 조건 적용)")
        StatusCounts statusCounts
) {

    public static PurchaseOrderListResponse of(Page<PurchaseOrderSummaryResponse> page, StatusCounts statusCounts) {
        return new PurchaseOrderListResponse(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages(), statusCounts);
    }
}
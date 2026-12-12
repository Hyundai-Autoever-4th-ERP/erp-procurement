package erp.procurement.purchaseorder.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

// 발주 확정 요청 (화면 PO-03)
public record PurchaseOrderConfirmRequest(
        @Schema(description = "화면을 열 때 받은 발주 버전 (상세 응답의 version, 서버 버전과 다르면 409)", example = "0")
        @NotNull
        Long version
) {
}
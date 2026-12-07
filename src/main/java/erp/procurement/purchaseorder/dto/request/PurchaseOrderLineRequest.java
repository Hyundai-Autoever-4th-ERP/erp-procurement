package erp.procurement.purchaseorder.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

// 발주 작성 요청의 품목 한 줄 (부품명·단가는 서버가 Item에서 가져와 채운다)
public record PurchaseOrderLineRequest(
        @Schema(description = "부품 SKU", example = "OIL-FLT-001")
        @NotBlank @Size(max = 80)
        String sku,
        @Schema(description = "발주 수량 (1 이상)", example = "10")
        @NotNull @Positive
        Integer quantity
) {
}
package erp.procurement.purchaseorder.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

// 발주 작성 요청 (화면 PO-02)
public record PurchaseOrderCreateRequest(
        @Schema(description = "공급사 코드", example = "VD-001")
        @NotBlank @Size(max = 60)
        String vendorCode,
        @Schema(description = "입고될 본사 창고 코드", example = "WH-HQ-001")
        @NotBlank @Size(max = 60)
        String targetWarehouseCode,
        @Schema(description = "도착 예정일 (오늘 이후, 한국 시간 기준)", example = "2026-12-11")
        @NotNull
        LocalDate expectedArrival,
        @Schema(description = "비고 (500자 이하)", example = "긴급 보충", nullable = true)
        @Size(max = 500)
        String note,
        // 품목 하나하나도 null이면 안 된다 (@Valid는 null 항목을 건너뛰고 검사하지 않는다)
        @Schema(description = "품목 목록 (1~100개, 같은 SKU는 한 줄로)")
        @NotNull @Size(min = 1, max = 100)
        List<@NotNull @Valid PurchaseOrderLineRequest> lines
) {
}
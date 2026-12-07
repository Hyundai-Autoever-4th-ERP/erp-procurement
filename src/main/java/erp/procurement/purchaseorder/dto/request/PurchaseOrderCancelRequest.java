package erp.procurement.purchaseorder.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 발주 취소 요청 (화면 PO-03 취소 사유 입력)
public record PurchaseOrderCancelRequest(
        @Schema(description = "취소 사유 (공백 불가, 200자 이하)", example = "공급사 단종으로 발주 취소")
        @NotBlank @Size(max = 200)
        String reason
) {
}
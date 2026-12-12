package erp.procurement.purchaseorder.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// 발주 취소 요청 (화면 PO-03 취소 사유 입력)
public record PurchaseOrderCancelRequest(
        @Schema(description = "화면을 열 때 받은 발주 버전 (상세 응답의 version, 서버 버전과 다르면 409)", example = "0")
        @NotNull
        Long version,
        @Schema(description = "취소 사유 (공백 불가, 200자 이하)", example = "공급사 단종으로 발주 취소")
        @NotBlank @Size(max = 200)
        String reason
) {
}
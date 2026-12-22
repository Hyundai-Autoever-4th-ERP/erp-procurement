package erp.procurement.vendor.dto.response;

import erp.procurement.vendor.Vendor;
import io.swagger.v3.oas.annotations.media.Schema;

// 공급사 목록 조회 응답(코드, 이름, 활성화여부만 포함)
public record VendorSummaryResponse(
        @Schema(description = "공급사 코드", example = "VD-001")
        String code,
        @Schema(description = "공급사명", example = "모비스코리아")
        String name,
        @Schema(description = "담당자명 (없으면 null)", example = "김태훈", nullable = true)
        String contactPerson,
        @Schema(description = "전화번호 (없으면 null)", example = "02-1234-5678", nullable = true)
        String phone,
        @Schema(description = "공급사 주소 (없으면 null)", example = "서울특별시 강남구 역삼동", nullable = true)
        String address,
        @Schema(description = "거래 가능 여부 (false: 거래 중단)", example = "true")
        boolean active
) {

    public static VendorSummaryResponse from(Vendor vendor) {
        return new VendorSummaryResponse(
                vendor.getCode(), vendor.getName(), vendor.getContactPerson(),
                vendor.getPhone(), vendor.getAddress(), vendor.isActive());
    }
}
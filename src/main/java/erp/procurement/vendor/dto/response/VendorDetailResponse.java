package erp.procurement.vendor.dto.response;

import erp.procurement.vendor.Vendor;
import io.swagger.v3.oas.annotations.media.Schema;

// 공급사 상세 조회 응답(한 공급사의 세부 정보를 포함)
public record VendorDetailResponse(
        @Schema(description = "공급사 코드", example = "VD-001")
        String code,
        @Schema(description = "공급사명", example = "모비스코리아")
        String name,
        @Schema(description = "담당자명", example = "김태훈")
        String contactPerson,
        @Schema(description = "전화번호", example = "02-1234-5678")
        String phone,
        @Schema(description = "공급사 주소", example = "서울특별시 강남구 역삼동")
        String address,
        @Schema(description = "거래 가능 여부 (false: 거래 중단)", example = "true")
        boolean active
) {
    public static VendorDetailResponse from(Vendor vendor) {
        return new VendorDetailResponse(
                vendor.getCode(), vendor.getName(), vendor.getContactPerson(),
                vendor.getPhone(), vendor.getAddress(), vendor.isActive());
    }
}
package erp.procurement.vendor.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// 공급사 수정 요청 (모든 필드 선택: 보낸 필드만 바뀌고, 보내지 않은 필드는 그대로)
// code는 변경 불가라 받지 않는다
public record VendorUpdateRequest(

        // 공급사명: 보낼 거면 공백만 있는 값은 불가 (null은 허용 = 변경 안 함)
        @Schema(description = "공급사명 (생략 시 유지, 빈 값 불가)", example = "모비스코리아")
        @Pattern(regexp = ".*\\S.*", message = "공급사명은 공백일 수 없습니다.")
        @Size(max = 100, message = "공급사명은 100자 이하여야 합니다.")
        String name,

        @Schema(description = "담당자명 (생략 시 유지, \"\"면 비움)", example = "박지은")
        @Size(max = 50, message = "담당자명은 50자 이하여야 합니다.")
        String contactPerson,

        @Schema(description = "전화번호 (생략 시 유지, \"\"면 비움)", example = "02-1234-5678")
        @Size(max = 30, message = "전화번호는 30자 이하여야 합니다.")
        String phone,

        @Schema(description = "공급사 주소 (생략 시 유지, \"\"면 비움)", example = "서울특별시 강남구 역삼동")
        @Size(max = 200, message = "주소는 200자 이하여야 합니다.")
        String address,

        // 거래 여부: true = 재개, false = 중단, null = 변경 안 함
        @Schema(description = "거래 가능 여부 (false: 거래 중단, true: 거래 재개, 생략 시 유지)", example = "true")
        Boolean active
) {
}
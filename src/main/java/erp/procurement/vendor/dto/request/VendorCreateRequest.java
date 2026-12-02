package erp.procurement.vendor.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// 공급사 등록 요청 (JSON 본문 → 이 객체로 변환된 뒤 @Valid로 검증)
public record VendorCreateRequest(

        // 공급사 코드: 필수, VD-숫자 3자리
        @Schema(description = "공급사 코드 (대문자 VD- + 숫자 3자리, 등록 후 변경 불가)", example = "VD-007")
        @NotBlank(message = "공급사 코드는 필수입니다.")
        @Pattern(regexp = "^VD-\\d{3}$", message = "공급사 코드는 VD-숫자 3자리 형식이어야 합니다.")
        String code,

        // 공급사명: 필수
        @Schema(description = "공급사명", example = "대성정밀")
        @NotBlank(message = "공급사명은 필수입니다.")
        @Size(max = 100, message = "공급사명은 100자 이하여야 합니다.")
        String name,

        // 담당자명, 전화번호, 주소: 선택
        @Schema(description = "담당자명", example = "윤가영")
        @Size(max = 50, message = "담당자명은 50자 이하여야 합니다.")
        String contactPerson,

        @Schema(description = "전화번호", example = "031-888-1234")
        @Size(max = 30, message = "전화번호는 30자 이하여야 합니다.")
        String phone,

        @Schema(description = "공급사 주소", example = "경기도 화성시 남양읍")
        @Size(max = 200, message = "주소는 200자 이하여야 합니다.")
        String address
) {
}
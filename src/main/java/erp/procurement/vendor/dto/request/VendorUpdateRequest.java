package erp.procurement.vendor.dto.request;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// 공급사 수정 요청 (모든 필드 선택: 보낸 필드만 바뀌고, 보내지 않은 필드는 그대로)
// code는 변경 불가라 받지 않는다
public record VendorUpdateRequest(

        // 공급사명: 보낼 거면 공백만 있는 값은 불가 (null은 허용 = 변경 안 함)
        @Pattern(regexp = ".*\\S.*", message = "공급사명은 공백일 수 없습니다.")
        @Size(max = 100, message = "공급사명은 100자 이하여야 합니다.")
        String name,

        @Size(max = 50, message = "담당자명은 50자 이하여야 합니다.")
        String contactPerson,

        @Size(max = 30, message = "전화번호는 30자 이하여야 합니다.")
        String phone,

        @Size(max = 200, message = "주소는 200자 이하여야 합니다.")
        String address,

        // 거래 여부: true = 재개, false = 중단, null = 변경 안 함
        Boolean active
) {
}
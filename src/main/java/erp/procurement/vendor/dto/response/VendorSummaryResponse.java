package erp.procurement.vendor.dto.response;

import erp.procurement.vendor.Vendor;

// 공급사 목록 조회 응답(코드, 이름, 활성화여부만 포함)
public record VendorSummaryResponse(String code, String name, boolean active) {

    public static VendorSummaryResponse from(Vendor vendor) {
        return new VendorSummaryResponse(vendor.getCode(), vendor.getName(), vendor.isActive());
    }
}
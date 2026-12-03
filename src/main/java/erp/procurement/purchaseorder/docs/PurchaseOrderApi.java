package erp.procurement.purchaseorder.docs;

import erp.procurement.purchaseorder.PurchaseOrderStatus;
import erp.procurement.purchaseorder.dto.response.PurchaseOrderKpiResponse;
import erp.procurement.purchaseorder.dto.response.PurchaseOrderListResponse;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

// 구매 발주 API의 URL 매핑 (Swagger 설명은 문서 커밋에서 추가, 컨트롤러는 이 인터페이스를 구현해서 로직만 가짐)
@RequestMapping("/api/v1/purchase-orders")
public interface PurchaseOrderApi {

    @GetMapping
    PurchaseOrderListResponse getPurchaseOrders(
            @RequestParam(name = "status", required = false) PurchaseOrderStatus status,
            @RequestParam(name = "vendorCode", required = false) String vendorCode,
            @RequestParam(name = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(name = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(name = "delayed", required = false) Boolean delayed,
            @RequestParam(name = "keyword", required = false) String keyword,
            @ParameterObject @PageableDefault(size = 20, sort = "poNumber", direction = Sort.Direction.DESC) Pageable pageable);

    @GetMapping("/summary")
    PurchaseOrderKpiResponse getKpi();
}
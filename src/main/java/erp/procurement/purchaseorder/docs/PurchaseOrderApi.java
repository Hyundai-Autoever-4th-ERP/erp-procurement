package erp.procurement.purchaseorder.docs;

import erp.procurement.common.auth.AuthUser;
import erp.procurement.common.auth.CurrentUser;
import erp.procurement.common.auth.RequireRoles;
import erp.procurement.common.auth.Role;
import erp.procurement.common.response.ApiResult;
import erp.procurement.purchaseorder.PurchaseOrderStatus;
import erp.procurement.purchaseorder.dto.request.PurchaseOrderCancelRequest;
import erp.procurement.purchaseorder.dto.request.PurchaseOrderConfirmRequest;
import erp.procurement.purchaseorder.dto.request.PurchaseOrderCreateRequest;
import erp.procurement.purchaseorder.dto.request.PurchaseOrderReceiveRequest;
import erp.procurement.purchaseorder.dto.request.PurchaseOrderUpdateRequest;
import erp.procurement.purchaseorder.dto.response.PurchaseOrderDetailResponse;
import erp.procurement.purchaseorder.dto.response.PurchaseOrderKpiResponse;
import erp.procurement.purchaseorder.dto.response.PurchaseOrderListResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

// 구매 발주 API의 Swagger 문서 + URL 매핑 (컨트롤러는 이 인터페이스를 구현해서 로직만 가짐)
@Tag(name = "구매 발주", description = "구매 발주(PO) 작성·목록·KPI·상세 조회·초안 수정·확정·취소·입고 API")
@RequestMapping("/api/v1/purchase-orders")
public interface PurchaseOrderApi {

    @Operation(summary = "구매 발주 목록 조회", description = """
            구매 발주 목록을 페이지 단위로 조회합니다. (화면 PO-01 표와 상태 탭)

            **허용 역할**: ADMIN, HQ_MANAGER, HQ_STAFF

            **동작 규칙**
            - 모든 검색 조건은 선택입니다. 여러 개를 보내면 모두 만족하는 발주만 조회합니다.
            - `from`, `to`는 작성일 기준이며 **둘 다 보내거나 둘 다 생략**합니다. 두 날짜를 포함하고, 최대 365일입니다.
            - `delayed=true`는 확정(`CONFIRMED`) 상태이면서 도착 예정일이 오늘(한국 시간) 이전인 발주만 조회합니다. 생략하거나 `false`면 지연 여부로 거르지 않습니다.
            - `keyword`는 발주번호나 공급사명의 일부로 검색합니다. 대소문자를 구분하지 않고 앞뒤 공백은 무시합니다.
            - 기본값은 한 페이지 20개, 발주번호 내림차순(최신순)입니다. `page`는 **0부터** 시작합니다.
            - 정렬(`sort`)은 `poNumber`, `vendorName`, `totalAmount`, `expectedArrival`만 가능합니다. 예: `sort=totalAmount,desc`
            - 정렬 값이 같으면 발주번호 내림차순으로 순서를 고정합니다. 도착 예정일이 없는 발주는 항상 맨 뒤입니다.
            - `statusCounts`(상태 탭 건수)는 `status`를 **뺀** 나머지 조건을 적용한 건수입니다. 어느 탭을 보고 있어도 탭 숫자는 같습니다.
            """)
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = LIST_RESPONSE)))
    @ApiResponse(responseCode = "400", description = """
            요청 값 오류
            - 없는 상태 값 (예: `status=CANCELED`, `status=draft`)
            - 날짜 형식 오류 (`yyyy-MM-dd`가 아님)
            - `from`, `to` 중 하나만 보냄
            - `from`이 `to`보다 늦음
            - 기간이 365일을 넘음
            - `delayed`가 true/false가 아님
            - 허용하지 않는 정렬 필드 (예: `sort=note,asc`)
            """,
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = INVALID_REQUEST)))
    @RequireRoles({Role.ADMIN, Role.HQ_MANAGER, Role.HQ_STAFF})
    @GetMapping
    ApiResult<PurchaseOrderListResponse> getPurchaseOrders(
            @Parameter(description = "상태 (DRAFT: 작성 중, CONFIRMED: 확정·입고 대기, RECEIVING: 입고 처리 중, RECEIVED: 입고 완료, CANCELLED: 취소, 생략: 전체)")
            @RequestParam(name = "status", required = false) PurchaseOrderStatus status,
            @Parameter(description = "공급사 코드 (정확히 일치)", example = "VD-001")
            @RequestParam(name = "vendorCode", required = false) String vendorCode,
            @Parameter(description = "작성일 시작 (yyyy-MM-dd, to와 함께 사용)", example = "2026-11-01")
            @RequestParam(name = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "작성일 끝 (yyyy-MM-dd, 이 날짜 포함, from과 함께 사용)", example = "2026-12-03")
            @RequestParam(name = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "true: 지연 발주만 (확정 + 도착 예정일 경과), 생략·false: 거르지 않음")
            @RequestParam(name = "delayed", required = false) Boolean delayed,
            @Parameter(description = "검색어 (발주번호나 공급사명의 일부)", example = "만도")
            @RequestParam(name = "keyword", required = false) String keyword,
            @ParameterObject @PageableDefault(size = 20, sort = "poNumber", direction = Sort.Direction.DESC) Pageable pageable);

    @Operation(summary = "구매 발주 KPI 요약", description = """
            구매 발주 현황 숫자 4개를 조회합니다. (화면 PO-01 상단 KPI 카드)

            **허용 역할**: ADMIN, HQ_MANAGER, HQ_STAFF

            **동작 규칙**
            - 목록 조회의 검색 조건과 상관없는 **전체 현황**입니다. 파라미터를 받지 않습니다.
            - `activeTotal`: 취소(`CANCELLED`)를 뺀 전체 발주 수
            - `draft`: 승인 대기 (작성 중, `DRAFT`)
            - `confirmed`: 도착 예정 (확정, 입고 대기, `CONFIRMED`)
            - `delayed`: 확정 상태이면서 도착 예정일이 오늘(한국 시간) 이전인 발주 수. `confirmed`에 포함된 숫자입니다.
            - 지연 기준은 목록 조회의 `delayed=true`와 같습니다.
            """)
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = KPI_RESPONSE)))
    @RequireRoles({Role.ADMIN, Role.HQ_MANAGER, Role.HQ_STAFF})
    @GetMapping("/summary")
    ApiResult<PurchaseOrderKpiResponse> getKpi();

    @Operation(summary = "구매 발주 상세 조회", description = """
            발주번호로 한 발주의 헤더와 품목 목록을 조회합니다. (화면 PO-03)

            **허용 역할**: ADMIN, HQ_MANAGER, HQ_STAFF

            **동작 규칙**
            - 품목은 라인 번호 순서입니다.
            - 품목의 부품명·단가는 **작성 시점** 값입니다. 이후 부품 마스터의 이름·단가가 바뀌어도 그대로입니다.
            - 확정·입고·취소 정보는 해당 단계 전이면 `null`입니다.
            - `version`은 수정·확정·취소할 때 그대로 보내야 하는 값입니다. 화면을 열 때 받아 두세요.
            """)
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = DETAIL_RESPONSE)))
    @ApiResponse(responseCode = "404", description = "해당 발주번호의 발주가 없음",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = PURCHASE_ORDER_NOT_FOUND)))
    @RequireRoles({Role.ADMIN, Role.HQ_MANAGER, Role.HQ_STAFF})
    @GetMapping("/{poNumber}")
    ApiResult<PurchaseOrderDetailResponse> getPurchaseOrder(
            @Parameter(description = "발주번호", example = "PO-2026-0003")
            @PathVariable("poNumber") String poNumber);

    @Operation(summary = "구매 발주 작성", description = """
            새 구매 발주를 작성 중(`DRAFT`) 상태로 만듭니다. (화면 PO-02)

            **허용 역할**: ADMIN, HQ_MANAGER, HQ_STAFF

            **동작 규칙**
            - 품목은 SKU와 수량만 보냅니다. 부품명·단가는 서버가 부품 정보에서 **지금 값**을 가져와 저장합니다. 이후 부품 단가가 바뀌어도 이 발주는 그대로입니다.
            - 품목은 1~100개, 수량은 1 이상, 같은 SKU는 한 줄로 합쳐서 보냅니다.
            - 도착 예정일은 오늘(한국 시간) 이후여야 합니다.
            - 발주번호는 `PO-{연도}-{순번}`으로 자동 부여됩니다. (순번은 0001부터, 9999 다음은 10000)
            - 작성자는 로그인 사용자입니다.
            - 성공하면 `Location` 헤더에 새 발주의 주소가 담깁니다.
            """)
    @ApiResponse(responseCode = "201", description = "작성 성공 (작성된 발주 상세 반환)", useReturnTypeSchema = true,
            headers = @Header(name = "Location", description = "새 발주 주소 (예: /api/v1/purchase-orders/PO-2026-0007)",
                    schema = @Schema(type = "string")),
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = CREATE_RESPONSE)))
    @ApiResponse(responseCode = "400", description = """
            요청 값 오류
            - 필수값 누락 (`vendorCode`, `targetWarehouseCode`, `expectedArrival`, `lines`, 품목의 `sku`·`quantity`)
            - 품목 0개 또는 100개 초과, 수량 1 미만
            - 같은 SKU가 두 줄
            - 도착 예정일이 오늘보다 이전
            - 비고 500자 초과, JSON 형식 오류
            """,
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = INVALID_REQUEST)))
    @ApiResponse(responseCode = "404", description = "공급사 또는 부품이 없음",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = {
                            @ExampleObject(name = "공급사 없음", value = VENDOR_NOT_FOUND),
                            @ExampleObject(name = "부품 없음", value = ITEM_NOT_FOUND)
                    }))
    @ApiResponse(responseCode = "409", description = "거래 중단된 공급사·부품, 또는 동시 작성으로 발주번호가 겹침 (다시 요청)",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = {
                            @ExampleObject(name = "거래 중단 공급사", value = VENDOR_INACTIVE),
                            @ExampleObject(name = "거래 중단 부품", value = ITEM_INACTIVE),
                            @ExampleObject(name = "발주번호 충돌", value = PURCHASE_ORDER_NUMBER_CONFLICT)
                    }))
    @ApiResponse(responseCode = "503", description = "부품 서비스 장애·응답 지연으로 부품 정보를 불러오지 못함 (잠시 후 다시 요청)",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = ITEM_SERVICE_UNAVAILABLE)))
    @RequireRoles({Role.ADMIN, Role.HQ_MANAGER, Role.HQ_STAFF})
    @PostMapping
    ResponseEntity<ApiResult<PurchaseOrderDetailResponse>> createPurchaseOrder(
            @Parameter(hidden = true) @CurrentUser AuthUser user,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = PurchaseOrderCreateRequest.class),
                            examples = @ExampleObject(value = CREATE_REQUEST)))
            @Valid @RequestBody PurchaseOrderCreateRequest request);

    @Operation(summary = "구매 발주 초안 수정", description = """
            작성 중(`DRAFT`) 발주의 헤더와 품목을 고칩니다. (화면 PO-02)

            **허용 역할**: ADMIN, HQ_MANAGER, HQ_STAFF

            **동작 규칙**
            - `DRAFT` 상태만 수정할 수 있습니다. 확정 후에는 취소하고 다시 작성합니다.
            - **보낸 필드만 바뀝니다.** 보내지 않은 필드는 그대로입니다. 바꿀 값이 하나도 없으면 400입니다.
            - `note`에 빈 문자열(`""`)을 보내면 비고를 지웁니다.
            - `lines`를 보내면 품목 전체를 교체하고, 라인 번호를 1부터 다시 매기고, 총액을 다시 계산합니다.
            - 이미 있던 SKU는 **작성 시점 부품명·단가**를 그대로 쓰고 수량만 바뀝니다. 새로 추가한 SKU만 부품 정보에서 **지금 값**을 가져옵니다.
            - 공급사는 바꿀 수 없습니다. 공급사를 바꾸려면 취소하고 다시 작성합니다.
            - **`version`(필수)**: 상세 조회에서 받은 버전을 보냅니다. 화면을 연 뒤 다른 직원이 이 발주를 바꿨으면 `409 CONCURRENT_MODIFICATION`입니다. 이 경우 요청은 저장되지 않습니다. 상세를 다시 조회해 다른 직원이 바꾼 내용을 보여 주고, 사용자가 확인한 뒤 자신의 수정을 최신 내용 위에 다시 반영해 저장합니다.
            - 409 뒤에 이전 입력값에 `version`만 새 값으로 바꿔 다시 보내지 않습니다. `lines`는 전체 교체라서, 그 사이 다른 직원이 추가·수정한 품목을 덮어쓰게 됩니다.
            - 성공하면 응답의 새 `version`으로 바꿔 두고 다음 요청에 사용합니다.
            - 같은 발주에 수정·확정·취소·입고가 동시에 들어오면 먼저 처리된 요청만 성공합니다.
            """)
    @ApiResponse(responseCode = "200", description = "수정 성공 (수정된 발주 상세 반환)", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = UPDATE_RESPONSE)))
    @ApiResponse(responseCode = "400", description = """
            요청 값 오류
            - `version` 누락
            - 버전 말고 바꿀 값이 하나도 없음 (`{"version": 0}`)
            - 도착 예정일이 오늘보다 이전
            - 입고 창고가 공백, 비고 500자 초과
            - 품목 0개 또는 100개 초과, 수량 1 미만, 같은 SKU가 두 줄
            - JSON 형식 오류
            """,
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = INVALID_REQUEST)))
    @ApiResponse(responseCode = "404", description = "발주 또는 새로 추가한 부품이 없음",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = {
                            @ExampleObject(name = "발주 없음", value = PURCHASE_ORDER_NOT_FOUND),
                            @ExampleObject(name = "부품 없음", value = ITEM_NOT_FOUND)
                    }))
    @ApiResponse(responseCode = "409", description = """
            수정할 수 없음
            - 발주가 `DRAFT`가 아님 (확정, 입고 완료, 취소)
            - 새로 추가한 부품이 거래 중단
            - 화면을 연 뒤 다른 직원이 먼저 수정함 (`version` 불일치. 저장되지 않았으므로 상세를 다시 조회해 바뀐 내용을 확인한 뒤 수정을 다시 반영)
            """,
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = {
                            @ExampleObject(name = "수정할 수 없는 상태", value = PURCHASE_ORDER_INVALID_STATUS),
                            @ExampleObject(name = "거래 중단 부품", value = ITEM_INACTIVE),
                            @ExampleObject(name = "동시 변경 충돌", value = CONCURRENT_MODIFICATION)
                    }))
    @ApiResponse(responseCode = "503", description = "부품 서비스 장애·응답 지연 (새로 추가한 SKU가 있을 때만)",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = ITEM_SERVICE_UNAVAILABLE)))
    @RequireRoles({Role.ADMIN, Role.HQ_MANAGER, Role.HQ_STAFF})
    @PatchMapping("/{poNumber}")
    ApiResult<PurchaseOrderDetailResponse> updatePurchaseOrder(
            @Parameter(description = "발주번호", example = "PO-2026-0005")
            @PathVariable("poNumber") String poNumber,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = PurchaseOrderUpdateRequest.class),
                            examples = @ExampleObject(value = UPDATE_REQUEST)))
            @Valid @RequestBody PurchaseOrderUpdateRequest request);

    @Operation(summary = "구매 발주 확정", description = """
            작성 중(`DRAFT`) 발주를 확정(`CONFIRMED`)합니다. 확정된 발주는 공급사에 전달되어 입고를 기다립니다. (화면 PO-03)

            **허용 역할**: ADMIN, HQ_MANAGER, HQ_STAFF

            **동작 규칙**
            - `DRAFT` 상태만 확정할 수 있습니다.
            - 공급사가 거래 중단 상태면 확정할 수 없습니다.
            - 확정자는 로그인 사용자, 확정 시각은 요청 시각(한국 시간)입니다.
            - **`version`(필수)**: 상세 조회에서 받은 버전을 보냅니다. 화면을 연 뒤 다른 직원이 이 발주를 바꿨으면 `409 CONCURRENT_MODIFICATION`입니다. 내가 확인하지 않은 내용이 확정되지 않게 하기 위해서입니다.
            - 같은 발주에 수정·확정·취소·입고가 동시에 들어오면 먼저 처리된 요청만 성공합니다.
            """)
    @ApiResponse(responseCode = "200", description = "확정 성공 (확정된 발주 상세 반환)", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = CONFIRM_RESPONSE)))
    @ApiResponse(responseCode = "400", description = """
            요청 값 오류
            - `version` 누락
            - 요청 본문 없음, JSON 형식 오류
            """,
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = INVALID_REQUEST)))
    @ApiResponse(responseCode = "404", description = "해당 발주번호의 발주가 없음",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = PURCHASE_ORDER_NOT_FOUND)))
    @ApiResponse(responseCode = "409", description = """
            확정할 수 없음
            - 발주가 `DRAFT`가 아님 (이미 확정, 입고 완료, 취소)
            - 공급사가 거래 중단 상태
            - 화면을 연 뒤 다른 직원이 먼저 수정함 (`version` 불일치. 상세를 다시 조회해 바뀐 내용을 확인한 뒤 다시 시도)
            """,
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = {
                            @ExampleObject(name = "확정할 수 없는 상태", value = PURCHASE_ORDER_INVALID_STATUS),
                            @ExampleObject(name = "거래 중단 공급사", value = VENDOR_INACTIVE),
                            @ExampleObject(name = "동시 변경 충돌", value = CONCURRENT_MODIFICATION)
                    }))
    @RequireRoles({Role.ADMIN, Role.HQ_MANAGER, Role.HQ_STAFF})
    @PostMapping("/{poNumber}/confirm")
    ApiResult<PurchaseOrderDetailResponse> confirmPurchaseOrder(
            @Parameter(hidden = true) @CurrentUser AuthUser user,
            @Parameter(description = "발주번호", example = "PO-2026-0005")
            @PathVariable("poNumber") String poNumber,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = PurchaseOrderConfirmRequest.class),
                            examples = @ExampleObject(value = CONFIRM_REQUEST)))
            @Valid @RequestBody PurchaseOrderConfirmRequest request);

    @Operation(summary = "구매 발주 취소", description = """
            입고 전 발주를 취소(`CANCELLED`)합니다. (화면 PO-03)

            **허용 역할**: ADMIN, HQ_MANAGER (HQ_STAFF는 취소할 수 없습니다)

            **동작 규칙**
            - `DRAFT`, `CONFIRMED` 상태만 취소할 수 있습니다. 입고 완료(`RECEIVED`)나 이미 취소된 발주는 취소할 수 없습니다.
            - 입고 처리 중(`RECEIVING`)인 발주는 재고가 이미 늘었을 수 있어 취소할 수 없습니다(`409 PURCHASE_ORDER_RECEIVING`). 입고를 다시 진행해 결과를 확정합니다.
            - 취소 사유는 필수입니다. (공백 불가, 200자 이하)
            - 취소자는 로그인 사용자, 취소 시각은 요청 시각(한국 시간)입니다.
            - 입고 전이므로 재고에는 영향이 없습니다.
            - **`version`(필수)**: 상세 조회에서 받은 버전을 보냅니다. 화면을 연 뒤 다른 직원이 이 발주를 바꿨으면 `409 CONCURRENT_MODIFICATION`입니다.
            - 같은 발주에 수정·확정·취소·입고가 동시에 들어오면 먼저 처리된 요청만 성공합니다.
            """)
    @ApiResponse(responseCode = "200", description = "취소 성공 (취소된 발주 상세 반환)", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = CANCEL_RESPONSE)))
    @ApiResponse(responseCode = "400", description = """
            요청 값 오류
            - 취소 사유 누락, 공백, 200자 초과
            - `version` 누락
            - 요청 본문 없음, JSON 형식 오류
            """,
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = INVALID_REQUEST)))
    @ApiResponse(responseCode = "404", description = "해당 발주번호의 발주가 없음",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = PURCHASE_ORDER_NOT_FOUND)))
    @ApiResponse(responseCode = "409", description = """
            취소할 수 없음
            - 발주가 입고 완료(`RECEIVED`)되었거나 이미 취소됨
            - 발주가 입고 처리 중(`RECEIVING`)이라 재고가 이미 반영됐을 수 있음 (입고를 다시 진행)
            - 화면을 연 뒤 다른 직원이 먼저 수정함 (`version` 불일치. 상세를 다시 조회해 바뀐 내용을 확인한 뒤 다시 시도)
            """,
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = {
                            @ExampleObject(name = "취소할 수 없는 상태", value = PURCHASE_ORDER_INVALID_STATUS),
                            @ExampleObject(name = "입고 처리 중", value = PURCHASE_ORDER_RECEIVING),
                            @ExampleObject(name = "동시 변경 충돌", value = CONCURRENT_MODIFICATION)
                    }))
    @RequireRoles({Role.ADMIN, Role.HQ_MANAGER})
    @PostMapping("/{poNumber}/cancel")
    ApiResult<PurchaseOrderDetailResponse> cancelPurchaseOrder(
            @Parameter(hidden = true) @CurrentUser AuthUser user,
            @Parameter(description = "발주번호", example = "PO-2026-0004")
            @PathVariable("poNumber") String poNumber,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = PurchaseOrderCancelRequest.class),
                            examples = @ExampleObject(value = CANCEL_REQUEST)))
            @Valid @RequestBody PurchaseOrderCancelRequest request);

    @Operation(summary = "구매 발주 입고", description = """
            확정(`CONFIRMED`)된 발주를 입고 완료(`RECEIVED`)로 바꾸고, 입고 창고의 재고를 늘립니다. (화면 PO-03)
            발주와 재고는 서로 다른 서비스라 한 번에 처리할 수 없어서, 입고 처리 중(`RECEIVING`)을 거쳐 진행합니다.

            **허용 역할**: ADMIN, HQ_MANAGER, HQ_STAFF

            **동작 규칙**
            - `CONFIRMED`, `RECEIVING` 상태만 입고할 수 있습니다. 작성 중(`DRAFT`), 이미 입고 완료(`RECEIVED`), 취소(`CANCELLED`)된 발주는 입고할 수 없습니다.
            - 처리 순서: 발주를 `RECEIVING`으로 먼저 저장 → 재고 서비스에 발주의 입고 창고(`targetWarehouseCode`)로 품목별 발주 수량만큼 재고 증가 요청 → 성공하면 `RECEIVED`
            - 전량 입고입니다. 품목별 입고 수량(`receivedQuantity`)이 발주 수량과 같아집니다.
            - 발주번호를 입고 번호로 보내므로 같은 발주를 여러 번 요청해도 재고는 한 번만 늘어납니다.
            - 재고 서비스가 입고 창고를 거절하면 재고가 바뀌지 않았으므로 발주를 `CONFIRMED`로 되돌리고 `409`입니다.
            - 재고 서비스 응답 지연·장애로 결과를 확인하지 못하면 발주는 `RECEIVING`으로 남고 `503`입니다. 재고가 이미 반영됐을 수 있으므로 취소할 수 없고, 상세를 다시 조회해 받은 버전으로 다시 입고합니다.
            - 입고자는 로그인 사용자, 입고 시각은 요청 시각(한국 시간)입니다.
            - **`version`(필수)**: 상세 조회에서 받은 버전을 보냅니다. 화면을 연 뒤 다른 직원이 이 발주를 바꿨으면 `409 CONCURRENT_MODIFICATION`입니다.
            - 같은 발주에 수정·확정·취소·입고가 동시에 들어오면 먼저 처리된 요청만 성공합니다.
            """)
    @ApiResponse(responseCode = "200", description = "입고 성공 (입고 완료된 발주 상세 반환)", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = RECEIVE_RESPONSE)))
    @ApiResponse(responseCode = "400", description = """
            요청 값 오류
            - `version` 누락
            - 요청 본문 없음, JSON 형식 오류
            """,
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = INVALID_REQUEST)))
    @ApiResponse(responseCode = "404", description = "해당 발주번호의 발주가 없음",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = PURCHASE_ORDER_NOT_FOUND)))
    @ApiResponse(responseCode = "409", description = """
            입고할 수 없음 (재고는 바뀌지 않음)
            - 발주가 `CONFIRMED`·`RECEIVING`이 아님 (작성 중, 이미 입고 완료, 취소)
            - 입고 창고가 사용 중인 본사 창고가 아님 (발주는 `CONFIRMED`로 되돌아감)
            - 화면을 연 뒤 다른 직원이 먼저 수정함 (`version` 불일치. 상세를 다시 조회해 바뀐 내용을 확인한 뒤 다시 시도)
            """,
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = {
                            @ExampleObject(name = "입고할 수 없는 상태", value = PURCHASE_ORDER_INVALID_STATUS),
                            @ExampleObject(name = "입고 창고 오류", value = INVALID_RECEIVING_WAREHOUSE),
                            @ExampleObject(name = "동시 변경 충돌", value = CONCURRENT_MODIFICATION)
                    }))
    @ApiResponse(responseCode = "503", description = "재고 서비스 장애·응답 지연으로 재고 반영 결과를 확인하지 못함 (발주는 `RECEIVING`으로 남음, 상세를 다시 조회해 받은 버전으로 다시 입고)",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = INVENTORY_SERVICE_UNAVAILABLE)))
    @RequireRoles({Role.ADMIN, Role.HQ_MANAGER, Role.HQ_STAFF})
    @PostMapping("/{poNumber}/receive")
    ApiResult<PurchaseOrderDetailResponse> receivePurchaseOrder(
            @Parameter(hidden = true) @CurrentUser AuthUser user,
            @Parameter(description = "발주번호", example = "PO-2026-0005")
            @PathVariable("poNumber") String poNumber,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = PurchaseOrderReceiveRequest.class),
                            examples = @ExampleObject(value = RECEIVE_REQUEST)))
            @Valid @RequestBody PurchaseOrderReceiveRequest request);

    // 요청 예시
    String CREATE_REQUEST = """
            {
              "vendorCode": "VD-001",
              "targetWarehouseCode": "WH-HQ-001",
              "expectedArrival": "2026-12-11",
              "note": "긴급 보충",
              "lines": [
                { "sku": "OIL-FLT-001", "quantity": 10 },
                { "sku": "BRK-PAD-FR-001", "quantity": 2 }
              ]
            }""";

    String CONFIRM_REQUEST = """
            {
              "version": 0
            }""";

    String RECEIVE_REQUEST = """
            {
              "version": 2
            }""";

    String CANCEL_REQUEST = """
            {
              "version": 0,
              "reason": "공급사 단종으로 발주 취소"
            }""";

    String UPDATE_REQUEST = """
            {
              "version": 0,
              "expectedArrival": "2026-12-18",
              "note": "점화코일 수량 조정",
              "lines": [
                { "sku": "SPK-PLG-IRD-04", "quantity": 40 },
                { "sku": "IGN-COIL-V6-01", "quantity": 10 },
                { "sku": "OIL-FLT-001", "quantity": 20 }
              ]
            }""";

    // 정상 응답 예시
    String LIST_RESPONSE = """
            {
              "success": true,
              "data": {
                "content": [
                  {
                    "poNumber": "PO-2026-0004",
                    "vendorCode": "VD-004",
                    "vendorName": "동방전장",
                    "lineCount": 2,
                    "totalAmount": 4210000.00,
                    "status": "CONFIRMED",
                    "expectedArrival": "2026-12-05",
                    "receivedAt": null,
                    "cancelledAt": null,
                    "createdBy": "HQ002",
                    "createdByName": "박철수",
                    "createdAt": "2026-11-28T09:30:00"
                  },
                  {
                    "poNumber": "PO-2026-0003",
                    "vendorCode": "VD-002",
                    "vendorName": "만도오토",
                    "lineCount": 3,
                    "totalAmount": 5070000.00,
                    "status": "CONFIRMED",
                    "expectedArrival": "2026-11-30",
                    "receivedAt": null,
                    "cancelledAt": null,
                    "createdBy": "HQ002",
                    "createdByName": "박철수",
                    "createdAt": "2026-11-19T09:30:00"
                  }
                ],
                "page": 0,
                "size": 20,
                "totalElements": 2,
                "totalPages": 1,
                "statusCounts": {
                  "all": 6,
                  "draft": 1,
                  "confirmed": 2,
                  "receiving": 0,
                  "received": 2,
                  "cancelled": 1
                }
              },
              "error": null
            }""";

    String KPI_RESPONSE = """
            {
              "success": true,
              "data": {
                "activeTotal": 5,
                "draft": 1,
                "confirmed": 2,
                "delayed": 1
              },
              "error": null
            }""";

    String DETAIL_RESPONSE = """
            {
              "success": true,
              "data": {
                "poNumber": "PO-2026-0003",
                "vendorCode": "VD-002",
                "vendorName": "만도오토",
                "targetWarehouseCode": "WH-HQ-001",
                "status": "CONFIRMED",
                "expectedArrival": "2026-11-30",
                "totalAmount": 150000.00,
                "note": "긴급 보충",
                "createdBy": "HQ002",
                "createdByName": "박철수",
                "createdAt": "2026-11-19T09:30:00",
                "confirmedBy": "HQ001",
                "confirmedByName": "김영희",
                "confirmedAt": "2026-11-19T14:00:00",
                "receivedBy": null,
                "receivedByName": null,
                "receivedAt": null,
                "cancelledAt": null,
                "cancelledBy": null,
                "cancelledByName": null,
                "cancelReason": null,
                "version": 2,
                "lines": [
                  {
                    "lineNo": 1,
                    "sku": "OIL-FLT-001",
                    "name": "오일필터",
                    "unitPrice": 12000.00,
                    "quantity": 10,
                    "receivedQuantity": 0,
                    "lineAmount": 120000.00
                  },
                  {
                    "lineNo": 2,
                    "sku": "AIR-FLT-002",
                    "name": "에어필터",
                    "unitPrice": 15000.00,
                    "quantity": 2,
                    "receivedQuantity": 0,
                    "lineAmount": 30000.00
                  }
                ]
              },
              "error": null
            }""";

    String CREATE_RESPONSE = """
            {
              "success": true,
              "data": {
                "poNumber": "PO-2026-0007",
                "vendorCode": "VD-001",
                "vendorName": "모비스코리아",
                "targetWarehouseCode": "WH-HQ-001",
                "status": "DRAFT",
                "expectedArrival": "2026-12-11",
                "totalAmount": 109000.00,
                "note": "긴급 보충",
                "createdBy": "HQ002",
                "createdByName": "박철수",
                "createdAt": "2026-12-04T13:00:00",
                "confirmedBy": null,
                "confirmedByName": null,
                "confirmedAt": null,
                "receivedBy": null,
                "receivedByName": null,
                "receivedAt": null,
                "cancelledAt": null,
                "cancelledBy": null,
                "cancelledByName": null,
                "cancelReason": null,
                "version": 0,
                "lines": [
                  {
                    "lineNo": 1,
                    "sku": "OIL-FLT-001",
                    "name": "오일필터",
                    "unitPrice": 3200.00,
                    "quantity": 10,
                    "receivedQuantity": 0,
                    "lineAmount": 32000.00
                  },
                  {
                    "lineNo": 2,
                    "sku": "BRK-PAD-FR-001",
                    "name": "브레이크 패드 (전륜)",
                    "unitPrice": 38500.00,
                    "quantity": 2,
                    "receivedQuantity": 0,
                    "lineAmount": 77000.00
                  }
                ]
              },
              "error": null
            }""";

    String CONFIRM_RESPONSE = """
            {
              "success": true,
              "data": {
                "poNumber": "PO-2026-0005",
                "vendorCode": "VD-003",
                "vendorName": "한라엔진부품",
                "targetWarehouseCode": "WH-HQ-003",
                "status": "CONFIRMED",
                "expectedArrival": "2026-12-16",
                "totalAmount": 1795000.00,
                "note": "점화 부품 발주 초안",
                "createdBy": "HQ002",
                "createdByName": "박철수",
                "createdAt": "2026-12-05T09:30:00",
                "confirmedBy": "HQ001",
                "confirmedByName": "김영희",
                "confirmedAt": "2026-12-06T10:15:00",
                "receivedBy": null,
                "receivedByName": null,
                "receivedAt": null,
                "cancelledAt": null,
                "cancelledBy": null,
                "cancelledByName": null,
                "cancelReason": null,
                "version": 2,
                "lines": [
                  {
                    "lineNo": 1,
                    "sku": "SPK-PLG-IRD-04",
                    "name": "스파크플러그 이리듐 4P",
                    "unitPrice": 28000.00,
                    "quantity": 40,
                    "receivedQuantity": 0,
                    "lineAmount": 1120000.00
                  },
                  {
                    "lineNo": 2,
                    "sku": "IGN-COIL-V6-01",
                    "name": "점화코일 V6 엔진용",
                    "unitPrice": 45000.00,
                    "quantity": 15,
                    "receivedQuantity": 0,
                    "lineAmount": 675000.00
                  }
                ]
              },
              "error": null
            }""";

    String CANCEL_RESPONSE = """
            {
              "success": true,
              "data": {
                "poNumber": "PO-2026-0004",
                "vendorCode": "VD-004",
                "vendorName": "동방전장",
                "targetWarehouseCode": "WH-HQ-001",
                "status": "CANCELLED",
                "expectedArrival": "2026-12-05",
                "totalAmount": 4210000.00,
                "note": "전장 부품 정기 발주",
                "createdBy": "HQ002",
                "createdByName": "박철수",
                "createdAt": "2026-11-28T09:30:00",
                "confirmedBy": "HQ002",
                "confirmedByName": "박철수",
                "confirmedAt": "2026-11-29T10:00:00",
                "receivedBy": null,
                "receivedByName": null,
                "receivedAt": null,
                "cancelledAt": "2026-12-06T10:20:00",
                "cancelledBy": "HQ001",
                "cancelledByName": "김영희",
                "cancelReason": "공급사 단종으로 발주 취소",
                "version": 2,
                "lines": [
                  {
                    "lineNo": 1,
                    "sku": "BAT-12V-60",
                    "name": "배터리 12V 60Ah",
                    "unitPrice": 95000.00,
                    "quantity": 30,
                    "receivedQuantity": 0,
                    "lineAmount": 2850000.00
                  },
                  {
                    "lineNo": 2,
                    "sku": "O2-SNS-UP-01",
                    "name": "산소센서 (상류)",
                    "unitPrice": 68000.00,
                    "quantity": 20,
                    "receivedQuantity": 0,
                    "lineAmount": 1360000.00
                  }
                ]
              },
              "error": null
            }""";

    String RECEIVE_RESPONSE = """
            {
              "success": true,
              "data": {
                "poNumber": "PO-2026-0005",
                "vendorCode": "VD-003",
                "vendorName": "한라엔진부품",
                "targetWarehouseCode": "WH-HQ-003",
                "status": "RECEIVED",
                "expectedArrival": "2026-12-16",
                "totalAmount": 1795000.00,
                "note": "점화 부품 발주 초안",
                "createdBy": "HQ002",
                "createdByName": "박철수",
                "createdAt": "2026-12-05T09:30:00",
                "confirmedBy": "HQ001",
                "confirmedByName": "김영희",
                "confirmedAt": "2026-12-06T10:15:00",
                "receivedBy": "HQ002",
                "receivedByName": "박철수",
                "receivedAt": "2026-12-16T14:20:00",
                "cancelledAt": null,
                "cancelledBy": null,
                "cancelledByName": null,
                "cancelReason": null,
                "version": 3,
                "lines": [
                  {
                    "lineNo": 1,
                    "sku": "SPK-PLG-IRD-04",
                    "name": "스파크플러그 이리듐 4P",
                    "unitPrice": 28000.00,
                    "quantity": 40,
                    "receivedQuantity": 40,
                    "lineAmount": 1120000.00
                  },
                  {
                    "lineNo": 2,
                    "sku": "IGN-COIL-V6-01",
                    "name": "점화코일 V6 엔진용",
                    "unitPrice": 45000.00,
                    "quantity": 15,
                    "receivedQuantity": 15,
                    "lineAmount": 675000.00
                  }
                ]
              },
              "error": null
            }""";

    String UPDATE_RESPONSE = """
            {
              "success": true,
              "data": {
                "poNumber": "PO-2026-0005",
                "vendorCode": "VD-003",
                "vendorName": "한라엔진부품",
                "targetWarehouseCode": "WH-HQ-003",
                "status": "DRAFT",
                "expectedArrival": "2026-12-18",
                "totalAmount": 1634000.00,
                "note": "점화코일 수량 조정",
                "createdBy": "HQ002",
                "createdByName": "박철수",
                "createdAt": "2026-12-05T09:30:00",
                "confirmedBy": null,
                "confirmedByName": null,
                "confirmedAt": null,
                "receivedBy": null,
                "receivedByName": null,
                "receivedAt": null,
                "cancelledAt": null,
                "cancelledBy": null,
                "cancelledByName": null,
                "cancelReason": null,
                "version": 2,
                "lines": [
                  {
                    "lineNo": 1,
                    "sku": "SPK-PLG-IRD-04",
                    "name": "스파크플러그 이리듐 4P",
                    "unitPrice": 28000.00,
                    "quantity": 40,
                    "receivedQuantity": 0,
                    "lineAmount": 1120000.00
                  },
                  {
                    "lineNo": 2,
                    "sku": "IGN-COIL-V6-01",
                    "name": "점화코일 V6 엔진용",
                    "unitPrice": 45000.00,
                    "quantity": 10,
                    "receivedQuantity": 0,
                    "lineAmount": 450000.00
                  },
                  {
                    "lineNo": 3,
                    "sku": "OIL-FLT-001",
                    "name": "오일필터",
                    "unitPrice": 3200.00,
                    "quantity": 20,
                    "receivedQuantity": 0,
                    "lineAmount": 64000.00
                  }
                ]
              },
              "error": null
            }""";

    // 오류 응답 예시
    String INVALID_REQUEST = """
            {
              "success": false,
              "data": null,
              "error": {
                "code": "INVALID_REQUEST",
                "message": "요청 값이 올바르지 않습니다."
              }
            }""";

    String PURCHASE_ORDER_NOT_FOUND = """
            {
              "success": false,
              "data": null,
              "error": {
                "code": "PURCHASE_ORDER_NOT_FOUND",
                "message": "구매 발주를 찾을 수 없습니다."
              }
            }""";

    String VENDOR_NOT_FOUND = """
            {
              "success": false,
              "data": null,
              "error": {
                "code": "VENDOR_NOT_FOUND",
                "message": "공급사를 찾을 수 없습니다."
              }
            }""";

    String ITEM_NOT_FOUND = """
            {
              "success": false,
              "data": null,
              "error": {
                "code": "ITEM_NOT_FOUND",
                "message": "부품을 찾을 수 없습니다."
              }
            }""";

    String VENDOR_INACTIVE = """
            {
              "success": false,
              "data": null,
              "error": {
                "code": "VENDOR_INACTIVE",
                "message": "거래가 중단된 공급사입니다."
              }
            }""";

    String ITEM_INACTIVE = """
            {
              "success": false,
              "data": null,
              "error": {
                "code": "ITEM_INACTIVE",
                "message": "거래가 중단된 부품입니다."
              }
            }""";

    String PURCHASE_ORDER_NUMBER_CONFLICT = """
            {
              "success": false,
              "data": null,
              "error": {
                "code": "PURCHASE_ORDER_NUMBER_CONFLICT",
                "message": "다른 발주와 발주번호가 겹쳤습니다. 다시 시도해 주세요."
              }
            }""";

    String PURCHASE_ORDER_INVALID_STATUS = """
            {
              "success": false,
              "data": null,
              "error": {
                "code": "PURCHASE_ORDER_INVALID_STATUS",
                "message": "현재 발주 상태에서는 할 수 없는 작업입니다."
              }
            }""";

    String PURCHASE_ORDER_RECEIVING = """
            {
              "success": false,
              "data": null,
              "error": {
                "code": "PURCHASE_ORDER_RECEIVING",
                "message": "입고 처리 중인 발주는 취소할 수 없습니다. 입고를 다시 진행해 주세요."
              }
            }""";

    String CONCURRENT_MODIFICATION = """
            {
              "success": false,
              "data": null,
              "error": {
                "code": "CONCURRENT_MODIFICATION",
                "message": "다른 사용자가 먼저 수정했습니다. 새로고침 후 다시 시도해 주세요."
              }
            }""";

    String ITEM_SERVICE_UNAVAILABLE = """
            {
              "success": false,
              "data": null,
              "error": {
                "code": "ITEM_SERVICE_UNAVAILABLE",
                "message": "부품 정보를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요."
              }
            }""";

    String INVALID_RECEIVING_WAREHOUSE = """
            {
              "success": false,
              "data": null,
              "error": {
                "code": "INVALID_RECEIVING_WAREHOUSE",
                "message": "입고 창고가 사용 중인 본사 창고가 아니어서 입고할 수 없습니다."
              }
            }""";

    String INVENTORY_SERVICE_UNAVAILABLE = """
            {
              "success": false,
              "data": null,
              "error": {
                "code": "INVENTORY_SERVICE_UNAVAILABLE",
                "message": "재고 반영 결과를 확인하지 못했습니다. 잠시 후 다시 입고해 주세요."
              }
            }""";
}
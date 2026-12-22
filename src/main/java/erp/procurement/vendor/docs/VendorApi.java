package erp.procurement.vendor.docs;

import erp.procurement.common.auth.RequireRoles;
import erp.procurement.common.auth.Role;
import erp.procurement.common.response.ApiResult;
import erp.procurement.common.response.PageResponse;
import erp.procurement.vendor.dto.request.VendorCreateRequest;
import erp.procurement.vendor.dto.request.VendorUpdateRequest;
import erp.procurement.vendor.dto.response.VendorDetailResponse;
import erp.procurement.vendor.dto.response.VendorSummaryResponse;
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
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

// 공급사 API의 Swagger 문서 + URL 매핑 (컨트롤러는 이 인터페이스를 구현해서 로직만 가짐)
@Tag(name = "공급사", description = "공급사 조회·등록·수정 API")
@RequestMapping("/api/v1/vendors")
public interface VendorApi {

    @Operation(summary = "공급사 목록 조회", description = """
            공급사 목록을 페이지 단위로 조회합니다.

            **허용 역할**: ADMIN, HQ_MANAGER, HQ_STAFF

            **동작 규칙**
            - `active`를 생략하면 활성·비활성 공급사를 모두 조회합니다.
            - 각 공급사의 담당자(`contactPerson`), 전화번호(`phone`), 주소(`address`)도 함께 담습니다. 값이 없으면 `null`입니다.
            - `keyword`는 공급사 코드나 이름의 일부로 검색합니다. 대소문자를 구분하지 않고 앞뒤 공백은 무시합니다.
            - 기본값은 한 페이지 20개, 코드 오름차순입니다.
            - `page`는 **0부터** 시작합니다.
            - 정렬(`sort`)은 `code`, `name`만 가능합니다. 예: `sort=name,desc`
            """)
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = LIST_RESPONSE)))
    @ApiResponse(responseCode = "400", description = """
            요청 값 오류
            - `active`가 true/false가 아님 (예: `active=abc`)
            - 허용하지 않는 정렬 필드 (예: `sort=password,asc`)
            """,
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = INVALID_REQUEST)))
    @RequireRoles({Role.ADMIN, Role.HQ_MANAGER, Role.HQ_STAFF})
    @GetMapping
    ApiResult<PageResponse<VendorSummaryResponse>> getVendors(
            @Parameter(description = "거래 가능 여부 (true: 활성만, false: 비활성만, 생략: 전체)")
            @RequestParam(name = "active", required = false) Boolean active,
            @Parameter(description = "검색어 (공급사 코드나 이름의 일부)", example = "모비스")
            @RequestParam(name = "keyword", required = false) String keyword,
            @ParameterObject @PageableDefault(size = 20, sort = "code") Pageable pageable);

    @Operation(summary = "공급사 상세 조회", description = """
            공급사 코드로 한 공급사의 상세 정보를 조회합니다.

            **허용 역할**: ADMIN, HQ_MANAGER, HQ_STAFF

            **동작 규칙**
            - 거래 중단(비활성) 공급사도 조회됩니다.
            """)
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = DETAIL_RESPONSE)))
    @ApiResponse(responseCode = "404", description = "해당 코드의 공급사가 없음",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = VENDOR_NOT_FOUND)))
    @RequireRoles({Role.ADMIN, Role.HQ_MANAGER, Role.HQ_STAFF})
    @GetMapping("/{code}")
    ApiResult<VendorDetailResponse> getVendor(
            @Parameter(description = "공급사 코드", example = "VD-001")
            @PathVariable("code") String code);

    @Operation(summary = "공급사 등록", description = """
            새 공급사를 등록합니다.

            **허용 역할**: ADMIN, HQ_MANAGER

            **동작 규칙**
            - 공급사 코드는 대문자 `VD-` + 숫자 3자리입니다. (예: `VD-007`)
            - 공급사 코드는 등록 후 바꿀 수 없습니다.
            - 새 공급사는 항상 거래 가능(활성) 상태로 등록됩니다.
            - 성공하면 `Location` 헤더에 새 공급사의 주소가 담깁니다.
            """)
    @ApiResponse(responseCode = "201", description = "등록 성공", useReturnTypeSchema = true,
            headers = @Header(name = "Location", description = "새 공급사 주소 (예: /api/v1/vendors/VD-007)",
                    schema = @Schema(type = "string")),
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = CREATE_RESPONSE)))
    @ApiResponse(responseCode = "400", description = """
            요청 값 오류
            - 필수값 누락 (`code`, `name`)
            - 코드 형식 위반 (예: `VD-12`, `VD-1000`, `vd-001`, `ABC-001`)
            - 글자 수 초과 (이름 100자, 담당자 50자, 전화번호 30자, 주소 200자)
            - JSON 형식 오류
            """,
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = INVALID_REQUEST)))
    @ApiResponse(responseCode = "409", description = "이미 사용 중인 공급사 코드",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = VENDOR_CODE_DUPLICATED)))
    @RequireRoles({Role.ADMIN, Role.HQ_MANAGER})
    @PostMapping
    ResponseEntity<ApiResult<VendorDetailResponse>> createVendor(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = VendorCreateRequest.class),
                            examples = @ExampleObject(value = CREATE_REQUEST)))
            @Valid @RequestBody VendorCreateRequest request);

    @Operation(summary = "공급사 수정·거래 중단·거래 재개", description = """
            공급사 정보를 수정하거나 거래 가능 여부를 바꿉니다.

            **허용 역할**: ADMIN, HQ_MANAGER

            **동작 규칙**
            - **보낸 필드만 바뀝니다.** 생략하거나 `null`이면 기존 값이 유지됩니다.
            - 담당자명, 전화번호, 주소를 비우려면 `null`이 아니라 `""`(빈 문자열)을 보냅니다.
            - 공급사명은 비울 수 없습니다.
            - 공급사 코드는 바꿀 수 없습니다.
            - `active: false`는 삭제가 아니라 거래 중단입니다. 과거 발주 이력은 그대로 남고, `active=true` 목록에서 빠집니다.
            - `active: true`로 보내면 거래가 재개됩니다.
            - 두 수정 요청이 같은 버전을 읽고 저장하면, 나중에 저장한 요청이 409를 받습니다. 다시 요청하면 됩니다.
            """)
    @ApiResponse(responseCode = "200", description = "수정 성공 (수정된 상세 정보 반환)", useReturnTypeSchema = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = UPDATE_RESPONSE)))
    @ApiResponse(responseCode = "400", description = """
            요청 값 오류
            - 공급사명을 빈 값이나 공백으로 보냄
            - 글자 수 초과 (이름 100자, 담당자 50자, 전화번호 30자, 주소 200자)
            - `active`가 true/false가 아님
            - JSON 형식 오류
            """,
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = INVALID_REQUEST)))
    @ApiResponse(responseCode = "404", description = "해당 코드의 공급사가 없음",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = VENDOR_NOT_FOUND)))
    @ApiResponse(responseCode = "409", description = "동시 수정 충돌 (다른 사용자가 먼저 수정함)",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ApiResult.class),
                    examples = @ExampleObject(value = CONCURRENT_MODIFICATION)))
    @RequireRoles({Role.ADMIN, Role.HQ_MANAGER})
    @PatchMapping("/{code}")
    ApiResult<VendorDetailResponse> updateVendor(
            @Parameter(description = "수정할 공급사 코드", example = "VD-001")
            @PathVariable("code") String code,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = VendorUpdateRequest.class),
                            examples = {
                                    @ExampleObject(name = "부분 수정", summary = "담당자만 변경", value = UPDATE_PARTIAL_REQUEST),
                                    @ExampleObject(name = "거래 중단", summary = "비활성화", value = UPDATE_DEACTIVATE_REQUEST),
                                    @ExampleObject(name = "거래 재개", summary = "활성화", value = UPDATE_ACTIVATE_REQUEST),
                                    @ExampleObject(name = "값 비우기", summary = "전화번호 비우기", value = UPDATE_CLEAR_REQUEST)
                            }))
            @Valid @RequestBody VendorUpdateRequest request);

    // 요청 예시
    String CREATE_REQUEST = """
            {
              "code": "VD-007",
              "name": "대성정밀",
              "contactPerson": "윤가영",
              "phone": "031-888-1234",
              "address": "경기도 화성시 남양읍"
            }""";

    String UPDATE_PARTIAL_REQUEST = """
            {
              "contactPerson": "박지은"
            }""";

    String UPDATE_DEACTIVATE_REQUEST = """
            {
              "active": false
            }""";

    String UPDATE_ACTIVATE_REQUEST = """
            {
              "active": true
            }""";

    String UPDATE_CLEAR_REQUEST = """
            {
              "phone": ""
            }""";

    // 정상 응답 예시
    String LIST_RESPONSE = """
            {
              "success": true,
              "data": {
                "content": [
                  {
                    "code": "VD-001",
                    "name": "모비스코리아",
                    "contactPerson": "김태훈",
                    "phone": "02-1234-5678",
                    "address": "서울특별시 강남구 역삼동",
                    "active": true
                  },
                  {
                    "code": "VD-002",
                    "name": "만도오토",
                    "contactPerson": "이수진",
                    "phone": "031-555-1212",
                    "address": "경기도 평택시 청북읍",
                    "active": true
                  }
                ],
                "page": 0,
                "size": 2,
                "totalElements": 6,
                "totalPages": 3
              },
              "error": null
            }""";

    String DETAIL_RESPONSE = """
            {
              "success": true,
              "data": {
                "code": "VD-001",
                "name": "모비스코리아",
                "contactPerson": "김태훈",
                "phone": "02-1234-5678",
                "address": "서울특별시 강남구 역삼동",
                "active": true
              },
              "error": null
            }""";

    String CREATE_RESPONSE = """
            {
              "success": true,
              "data": {
                "code": "VD-007",
                "name": "대성정밀",
                "contactPerson": "윤가영",
                "phone": "031-888-1234",
                "address": "경기도 화성시 남양읍",
                "active": true
              },
              "error": null
            }""";

    String UPDATE_RESPONSE = """
            {
              "success": true,
              "data": {
                "code": "VD-001",
                "name": "모비스코리아",
                "contactPerson": "박지은",
                "phone": "02-1234-5678",
                "address": "서울특별시 강남구 역삼동",
                "active": true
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

    String VENDOR_NOT_FOUND = """
            {
              "success": false,
              "data": null,
              "error": {
                "code": "VENDOR_NOT_FOUND",
                "message": "공급사를 찾을 수 없습니다."
              }
            }""";

    String VENDOR_CODE_DUPLICATED = """
            {
              "success": false,
              "data": null,
              "error": {
                "code": "VENDOR_CODE_DUPLICATED",
                "message": "이미 사용 중인 공급사 코드입니다."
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
}
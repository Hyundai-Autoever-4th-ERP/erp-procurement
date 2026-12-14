# ERP Procurement

## 공급사와 구매 발주

`GET /api/v1/vendors`에서 공급사를 선택한 뒤 `POST /api/v1/purchase-orders`로 발주를 작성합니다. 한 발주에는 서로 다른 품번을 1~100줄까지 넣고 각 수량은 1 이상으로 입력합니다.

- 작성 시 Item에서 부품명과 단가를 조회해 발주에 저장합니다. 미등록 품번은 404, 사용 중단 부품은 409입니다.
- `PATCH /api/v1/purchase-orders/{poNumber}`에서 품목 목록을 보내면 전체를 교체합니다. 기존 품번은 작성 당시 이름과 단가를 유지하고, 새 품번만 다시 조회합니다.
- 확정과 취소는 각각 발주 상세 주소 뒤에 `/confirm`, `/cancel`을 붙여 POST로 호출합니다. 목록과 집계는 발주 기본 경로 및 `/summary`에서 GET으로 조회합니다.

[개발 서버 명세](https://cog-erp.duckdns.org/docs/procurement) · [통합 Swagger](https://cog-erp.duckdns.org/swagger-ui/index.html)

## 로컬 실행

JDK 25와 Docker가 필요합니다. 클론한 저장소에서 커밋 훅을 한 번 설정하세요.

```sh
git config --local core.hooksPath .githooks
```

로컬 DB를 켜고 `local` 프로필로 앱을 실행하세요.

```sh
docker compose up -d
./gradlew bootRun --args='--spring.profiles.active=local'
```

확인·시연용 데모 발주까지 넣으려면 `local,demo` 프로필로 실행합니다.

```sh
./gradlew bootRun --args='--spring.profiles.active=local,demo'
```

`local` 프로필에서는 부품 정보를 Item 서비스 대신 고정값(`FixedItemClient`)으로 가져옵니다. 프로필 없이 실행하면 실제 Item 서비스(`item.base-url`, 기본값 `http://erp-item:8082`)를 호출하므로, 로컬에서는 발주 작성·품목 수정이 503이 됩니다. 테스트는 `test` 프로필로 실행되어 고정값을 씁니다.

IntelliJ에서는 프로젝트 SDK와 Gradle JVM을 25로 설정하고, 실행 설정의 Active profiles에 `local`(데모 데이터까지 넣으려면 `local,demo`)을 넣은 뒤 `ProcurementApplication`을 실행합니다. Windows 터미널에서는 `.\gradlew.bat bootRun --args='--spring.profiles.active=local'`을 사용합니다.

- 상태 확인 [Actuator Health](http://localhost:8084/actuator/health)
- API 문서 [Swagger UI](http://localhost:8084/swagger-ui/index.html)
- 테스트는 로컬 DB를 실행한 상태에서 `./gradlew test`로 확인합니다.


## API 응답 형식

모든 API는 팀 공통 형식으로 응답합니다.

```json
{ "success": true, "data": { "code": "VD-001", "name": "모비스코리아" }, "error": null }
```

```json
{ "success": false, "data": null, "error": { "code": "VENDOR_NOT_FOUND", "message": "공급사를 찾을 수 없습니다." } }
```

- 성공하면 `data`에 결과가 담기고, 실패하면 `error`에 에러 코드와 한글 메시지가 담깁니다.
- 프론트는 HTTP 상태 코드와 `error.code`로 분기합니다. 에러 코드 목록은 `ErrorCode`에 있습니다.

## 인증·인가

토큰의 서명·만료 검증은 API Gateway가 한 번 합니다. 이 서비스는 Gateway가 넘겨준 액세스 토큰(`Authorization: Bearer ...`)의 클레임만 읽어 역할을 검사합니다.

| 응답 | 경우 |
| --- | --- |
| 401 `UNAUTHORIZED` | 토큰이 없음, 토큰 형식 오류, 리프레시 토큰, 사번·역할 클레임 없음 |
| 403 `FORBIDDEN` | 허용되지 않은 역할 (지점 역할은 구매 API 전체, HQ_STAFF는 공급사 등록·수정) |

- 허용 역할은 API 인터페이스 메서드의 `@RequireRoles`에 적습니다.
- 컨트롤러에서 로그인 사용자는 `@CurrentUser AuthUser`로 받습니다.
- 헬스 체크(`/actuator`)와 Swagger 문서는 토큰 없이 접근할 수 있습니다.

### 로컬에서 토큰 만들기

로컬에서 이 서비스로 직접 요청할 때는 Gateway를 거치지 않으므로 서명 없는 토큰으로 확인할 수 있습니다. Swagger UI의 **Authorize**에 출력된 값을 넣습니다.

```sh
payload=$(printf '%s' '{"sub":"HQ001","name":"김영희","role":"HQ_MANAGER","tenancyType":"HQ","tenancyCode":"HQ","tokenType":"ACCESS"}' | base64 | tr '+/' '-_' | tr -d '=\n')
echo "local.$payload.local"
```

`role`을 `HQ_STAFF`, `BRANCH_STAFF` 등으로 바꿔 역할별 동작을 확인합니다. 이 방식이 통하므로 서비스 포트는 외부에 열지 않고 Gateway를 거쳐서만 접근해야 합니다.

## 로컬 DB 접속

| 접속 항목 | 값 |
| --- | --- |
| 주소 | `localhost:15434` |
| 데이터베이스 | `procurement_db` |
| 사용자 | `procurement_app` |
| 로컬 비밀번호 | `procurement_local` |

`docker compose down`으로 종료해도 데이터는 볼륨에 남습니다.

## SQL 파일

앱이 시작할 때 아래 순서로 실행합니다. 모두 여러 번 실행해도 결과가 같습니다.

| 파일 | 내용 | 실행 환경 |
| --- | --- | --- |
| `schema.sql` | 테이블 정의 | 모든 환경 |
| `master.sql` | 고객사 실제 데이터 (공급사 6곳) | 모든 환경 |
| `demo.sql` | 확인·시연용 데모 발주 6건 | `demo` 프로필에서만 |

처음 DB를 만들면 `vendors` 테이블에 공급사 6곳이 들어갑니다. 기존 로컬 DB는 앱을 실행하면 누락된 마스터가 추가됩니다.

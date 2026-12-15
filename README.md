# ERP Procurement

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

`local` 프로필에서는 부품 정보를 Item 서비스 대신 고정값(`FixedItemClient`)으로 가져오고, 입고 시 Inventory 서비스 호출은 건너뜁니다(`NoOpInventoryClient`). 프로필 없이 실행하면 실제 Item 서비스(`item.base-url`, 기본값 `http://erp-item:8082`)와 Inventory 서비스(`inventory.base-url`, 기본값 `http://erp-inventory:8083`)를 호출하므로, 로컬에서는 발주 작성·품목 수정·입고가 503이 됩니다. 테스트는 `test` 프로필로 실행되어 같은 대체 구현을 씁니다.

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

기본 설정에서는 앱을 시작할 때 아래 순서로 실행합니다. 공용 개발 서버는 `SPRING_SQL_INIT_MODE=never`로 기존 구매 테이블과 데이터를 유지합니다.

| 파일 | 내용 | 실행 환경 |
| --- | --- | --- |
| `schema.sql` | 테이블 정의 | 기본 SQL 초기화 사용 시 |
| `master.sql` | 고객사 실제 데이터 (공급사 6곳) | 기본 SQL 초기화 사용 시 |
| `demo.sql` | 확인·시연용 데모 발주 6건 | `demo` 프로필에서만 |

처음 DB를 만들면 `vendors` 테이블에 공급사 6곳이 들어갑니다. 기존 로컬 DB는 앱을 실행하면 누락된 마스터가 추가됩니다.

## 발주 확정 알림

기본 설정에서는 알림을 보내지 않습니다. 기능을 켜면 그때부터 **발주를 확정한 사람과 관계없이 작성자에게** `PO_CONFIRMED` 알림을 보냅니다. 이미 확정한 발주를 일괄 발송하지 않습니다.

| 구매 앱 환경변수 | 용도 |
| --- | --- |
| `NOTIFICATION_OUTBOX_ENABLED` | `true`일 때만 이벤트를 기록하고 전달합니다. 기본값은 `false`입니다. |
| `NOTIFICATION_SERVICE_URL` | 알림 서비스 내부 주소입니다. 기본값은 `http://erp-notification:8086`입니다. |
| `NOTIFICATION_PUBLISHER_TOKEN` | `erp-procurement`의 발신용 ACCESS 토큰 원문입니다. 토큰이 비면 이벤트를 저장하고 전송은 대기합니다. |

알림 서비스의 `NOTIFICATION_PUBLISHERS`에 `erp-procurement`를 등록하고 발신 역할 `NOTIFICATION_PUBLISHER`가 있는 서비스 토큰을 주입합니다. 토큰을 교체할 때는 새 설정으로 구매 앱을 다시 시작합니다. 비밀값을 저장소에 남기지 않습니다.

### 확정과 발송은 언제 끝날까요?

1. 기능을 켠 앱은 시작할 때 [전용 SQL](src/main/resources/notification-outbox.sql)로 `po_confirmation_outbox`와 대기 건 조회용 인덱스를 준비합니다. 일반 SQL 초기화가 꺼져 있어도 실행하므로 최초 적용 전 구매 DB의 테이블 생성 권한을 확인합니다.
2. 구매 DB가 발주 확정과 발송 대기 건을 함께 커밋합니다. 저장 실패 시 둘 다 롤백됩니다. 확정 이후 알림 서비스가 응답하지 않더라도 발주 상태는 유지합니다.
3. 5초마다 최대 20건을 하나씩 선점해 내부 `POST /internal/notifications/events`로 보냅니다. HTTP 202와 해당 이벤트의 접수 성공 응답을 모두 확인하면 `SENT`로 기록합니다. 발송 도중 종료되면 30초 후 다른 슬롯이 이어받을 수 있습니다.
4. 재전송할 때 `PO_CONFIRMED:{발주번호}`, 작성자 사번, 최초 확정 시각을 그대로 사용합니다. 확정 시각은 한국 시간 기준으로 마이크로초까지만 저장하고 UTC로 전달합니다. 같은 이벤트가 여러 번 도착해도 알림은 한 건만 남습니다.

### 지연되는 알림 확인

```sql
SELECT po_number, state, attempts, next_attempt_at, last_error
FROM po_confirmation_outbox
WHERE state <> 'SENT'
ORDER BY next_attempt_at NULLS LAST, po_number
LIMIT 20;
```

- `PENDING`은 발송 대기, `SENDING`은 선점 상태입니다. 일시 장애와 접수증 불일치는 5초부터 최대 15분까지 대기 시간을 늘려 재시도합니다. `HTTP_401`이나 `HTTP_403`이 계속되면 토큰 유효 기간과 발신자 설정을 확인합니다.
- `FAILED`는 400·409·422로 자동 전송을 중지한 상태입니다. 원본 발주와 이벤트 ID, 수신자, 확정 시각을 대조합니다. 원인을 해결한 뒤 해당 건에 한해 `state`를 `PENDING`으로, `next_attempt_at`을 현재 시각으로 바꾸면 다시 전송합니다.
- 기능을 끄면 기존 대기 건을 보존하고 신규 이벤트는 저장하지 않습니다. 다시 켜면 남은 대기 건을 이어서 처리합니다.

### 격리된 환경에서 자동 발송 확인

아래 검증은 **테스트용 발주를 실제로 확정**합니다. 구매·알림 앱과 Gateway를 준비하고 `BUYER_TOKEN`에 확정자, `RECIPIENT_TOKEN`에 작성자의 액세스 토큰을 환경변수로 지정합니다. 기본 Gateway 주소는 `http://127.0.0.1:8080`이며 `GATEWAY_URL`로 바꿀 수 있습니다.

```sh
python3 scripts/check-confirmation-outbox.py "$TEST_DRAFT_PO_NUMBER"
```

스크립트는 확정 전 알림이 없는지 검사한 뒤 발주 확정 API만 호출합니다. 30초 동안 작성자 알림함에 같은 발주 알림이 한 건 생기는지 확인합니다.

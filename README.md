# ERP Procurement

## 로컬 실행

JDK 25와 Docker가 필요합니다. 클론한 저장소에서 커밋 훅을 한 번 설정하세요.

```sh
git config --local core.hooksPath .githooks
```

로컬 DB를 켜고 앱을 실행하세요.

```sh
docker compose up -d
./gradlew bootRun
```

확인·시연용 데모 발주까지 넣으려면 `demo` 프로필로 실행합니다.

```sh
./gradlew bootRun --args='--spring.profiles.active=demo'
```

IntelliJ에서는 프로젝트 SDK와 Gradle JVM을 25로 설정하고 `ProcurementApplication`을 실행합니다. Windows 터미널에서는 `.\gradlew.bat bootRun`을 사용합니다.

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
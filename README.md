# moadream backoffice

운영자가 쓰는 관리 화면이다. 공유 DB를 사용하는 업무의 스키마는 backend가 소유한다. FAQ 관리는 backend 관리자 API를 사용한다.

| 항목 | 버전 |
|---|---|
| Java | 25 |
| Spring Boot | 4.2.0 |
| PostgreSQL | 18 |
| Gradle | 9.9.2 (wrapper) |

화면은 Thymeleaf 서버 렌더링이다. 라이브러리 버전은 Boot BOM을 그대로 따르고 개별로 지정하지 않는다.

| 환경 | 주소 |
|---|---|
| 운영 | https://admin.moadream.kr |
| 개발 | https://dev-admin.moadream.kr |

## 준비

- **JDK:** 따로 맞출 필요가 없다. Gradle이 JDK 25로 빌드를 돌리고(`gradle/gradle-daemon-jvm.properties`), 없으면 내려받는다. `./gradlew` 실행에는 JDK 17 이상이 필요하다.
- **Docker:** 테스트(Testcontainers)에 쓴다.
- **backend:** 테스트 DB는 `../backend`의 마이그레이션으로 만든다. backend repo를 이 repo와 같은 폴더에 받는다.
- **DB:** backend의 로컬 PostgreSQL을 같이 쓴다. backend에서 `docker compose up -d`로 띄우고 backend를 한 번 실행해 스키마를 만든다.
- **환경변수:** 로컬 실행에 필요한 값은 팀에서 받는다.

## 실행

```bash
./gradlew bootRun --args='--spring.profiles.active=local'
```

- 화면: http://localhost:8081
- 상태 확인: http://localhost:8081/actuator/health

테스트와 규칙 검사(CI와 같음):

```bash
./gradlew check
```

## 프로필

| 프로필 | 용도 |
|---|---|
| `local` | 로컬 개발. backend의 compose PostgreSQL에 붙고 8081 포트로 뜬다 |
| `develop` | 개발 서버 |
| `production` | 운영 서버 |

`develop`, `production`의 DB 접속 정보는 환경변수(`SPRING_DATASOURCE_URL` 등)로 넣는다. 비밀값은 repo에 두지 않는다.

## FAQ 관리자 API

FAQ 메뉴와 경로는 기본 비활성화 상태다. 관리자 HTTP 계약 및 서비스 간 인증이 준비된 뒤에만 `BACKOFFICE_FAQ_ENABLED=true`를 설정한다. 활성화 시 `faqServiceAuthentication` 이름의 `ClientHttpRequestInterceptor` 빈과 `BACKOFFICE_FAQ_BASE_URL`이 모두 필요하다. 인증 빈은 확정된 서비스 자격 증명을 적용해야 한다. 운영자 로그인은 기존 GitHub 조직 멤버십 검사를 사용한다.

| 환경변수 | 설명 |
|---|---|
| `BACKOFFICE_FAQ_BASE_URL` | 백엔드 기본 URL |
| `BACKOFFICE_FAQ_CONNECT_TIMEOUT` | 연결 제한 시간, 기본 2초 |
| `BACKOFFICE_FAQ_READ_TIMEOUT` | 응답 읽기 제한 시간, 기본 5초 |

FAQ 계층 테스트는 포트 대역 또는 모의 HTTP 서버로 실행한다. 실제 백엔드 관리자 API를 통한 연동 검증은 관리자 경로 등록과 인증 적용 뒤에 진행한다.

## 문서

- [코딩 규칙](documents/coding-rules.md): 패키지와 화면, 엔티티와 테이블, CI가 막는 것
- [디자인 시스템](documents/design-system.md): 토큰, 새 화면 틀, 컴포넌트
- [브랜치·커밋·PR](documents/git-workflow.md): 이름 규칙, 머지, 승격, 핫픽스, 배포, 알림
- [ADR](documents/adr/README.md): 트레이드오프가 있었던 결정

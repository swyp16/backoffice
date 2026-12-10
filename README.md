# moadream backoffice

운영자가 쓰는 관리 화면이다. DB에 붙지 않고 backend 관리자 API로 데이터를 읽고 쓴다.

| 항목 | 버전 |
|---|---|
| Java | 25 |
| Spring Boot | 4.2.0 |
| Gradle | 9.9.2 (wrapper) |

화면은 Thymeleaf 서버 렌더링이다. 라이브러리 버전은 Boot BOM을 그대로 따르고 개별로 지정하지 않는다.

| 환경 | 주소 |
|---|---|
| 운영 | https://admin.moadream.kr |
| 개발 | https://dev-admin.moadream.kr |

## 준비

- **JDK:** 따로 맞출 필요가 없다. Gradle이 JDK 25로 빌드를 돌리고(`gradle/gradle-daemon-jvm.properties`), 없으면 내려받는다. `./gradlew` 실행에는 JDK 17 이상이 필요하다.
- **backend:** 로컬 실행은 backend를 `local` 프로필로 함께 띄운다(8080).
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
| `local` | 로컬 개발. 8081 포트로 뜨고 로컬 backend(8080)를 부른다 |
| `develop` | 개발 서버 |
| `production` | 운영 서버 |

`develop`, `production`에는 backend 주소와 관리자 API 키를 환경변수 `BACKOFFICE_BACKEND_BASE_URL`, `BACKOFFICE_BACKEND_SECRET_KEY`로 넣는다. 비밀값은 repo에 두지 않는다.

## 문서

- [코딩 규칙](documents/coding-rules.md): 패키지와 화면, 데이터, CI가 막는 것
- [디자인 시스템](documents/design-system.md): 토큰, 새 화면 틀, 컴포넌트
- [브랜치·커밋·PR](documents/git-workflow.md): 이름 규칙, 머지, 승격, 핫픽스, 배포, 알림
- [ADR](documents/adr/README.md): 트레이드오프가 있었던 결정

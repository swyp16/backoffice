# 코딩 규칙

## 패키지와 화면

- 도메인별로 패키지를 나눈다: `kr.moadream.backoffice.<도메인>` (예: `inquiry`)
- 화면은 Thymeleaf 서버 렌더링이다. 템플릿은 `src/main/resources/templates/`, CSS·JS는 `src/main/resources/static/`에 둔다. 빌드 도구(Node)는 쓰지 않는다.
- 컨트롤러가 받는 폼과 화면에 넘기는 값은 record이고 이름은 `*Request`, `*Response`다. 엔티티를 화면에 넘기지 않는다.
- 상태를 바꾸는 요청은 POST 폼으로 보낸다. 폼은 `th:action`으로 만든다.
- 값은 `th:text`나 `[[...]]`로 출력한다. 이스케이프하지 않는 출력(`th:utext`, `[(...)]`)과 전처리(`__${...}__`)는 쓰지 않는다.
- 컨트롤러는 뷰 이름을 문자열 상수로 반환한다. 요청 값이나 DB 값으로 뷰 이름을 만들지 않는다.
- 스크립트와 스타일은 정적 파일로 둔다. 인라인 스크립트·스타일(`<script>` 본문, `style` 속성, `on*` 속성)은 쓰지 않는다.
- 화면의 틀(상단 바, 왼쪽 메뉴)과 스타일은 [디자인 시스템](design-system.md)을 따른다.

## 엔티티와 테이블

- 스키마는 backend의 Flyway가 소유한다. 여기서는 테이블을 만들거나 바꾸지 않고, 기동할 때 엔티티와 맞는지 검증만 한다(`ddl-auto: validate`).
- 엔티티는 backend [코딩 규칙](https://github.com/swyp16/backend/blob/develop/documents/coding-rules.md)의 엔티티와 테이블 절을 그대로 따른다. `BaseEntity`·`NanoId`·`CommonConfig`(Clock, KST)는 backend와 같은 코드다.
- 백오피스가 쓰기를 담당하는 테이블은 JPA를 사용하고 서비스에서 트랜잭션을 연다. FAQ는 백엔드 관리자 API를 호출하며, 백엔드 FAQ 업무가 쓰기와 트랜잭션을 담당한다.
- 테스트 DB는 같은 이름의 backend 브랜치 마이그레이션(`../backend`)과 테스트 전용 마이그레이션(`src/test/resources/db/migration`)으로 만든다. 엔티티는 backend 마이그레이션이 먼저 있어야 테스트를 통과한다.
- 테이블에 쓰는 기능을 만들면 backend 코딩 규칙의 테이블 쓰기 담당 표에 `backoffice`로 적는다.

## CI가 막는 것

| 도구 | 규칙 |
|---|---|
| Checkstyle | 들여쓰기 4칸, 미사용·와일드카드 import |
| ArchUnit | DTO의 엔티티 의존, 컨트롤러(`@Controller`, `@RestController`)의 Repository·엔티티 의존, 컨트롤러의 `@Transactional`, 도메인 사이 패키지 순환, `LocalDateTime`, 현재 시각 직접 호출, `BaseEntity` 미상속·직접 정의한 PK, 이름이 `Amount`·`Price`로 끝나는데 `long`·`Long`이 아닌 필드, 문자열이 아닌 enum 저장 |
| 템플릿 검사 | 이스케이프하지 않는 출력(`th:utext`, `data-th-utext`, `[(...)]`), 전처리(`__${...}__`) |

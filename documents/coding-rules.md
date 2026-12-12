# 코딩 규칙

## 패키지와 화면

- 도메인별로 패키지를 나눈다: `kr.moadream.backoffice.<도메인>` (예: `inquiry`)
- 화면은 Thymeleaf 서버 렌더링이다. 템플릿은 `src/main/resources/templates/`, CSS·JS는 `src/main/resources/static/`에 둔다. 빌드 도구(Node)는 쓰지 않는다.
- 컨트롤러가 받는 폼과 화면에 넘기는 값은 record이고 이름은 `*Request`, `*Response`다.
- 상태를 바꾸는 요청은 POST 폼으로 보낸다. 폼은 `th:action`으로 만든다.
- 값은 `th:text`나 `[[...]]`로 출력한다. 이스케이프하지 않는 출력(`th:utext`, `[(...)]`)과 전처리(`__${...}__`)는 쓰지 않는다.
- 컨트롤러는 뷰 이름을 문자열 상수로 반환한다. 요청 값이나 API 응답 값으로 뷰 이름을 만들지 않는다.
- 스크립트와 스타일은 정적 파일로 둔다. 인라인 스크립트·스타일(`<script>` 본문, `style` 속성, `on*` 속성)은 쓰지 않는다.
- 화면의 틀(상단 바, 왼쪽 메뉴)과 스타일은 [디자인 시스템](design-system.md)을 따른다.

## 데이터

- DB에 붙지 않는다. 데이터는 backend 관리자 API로 읽고 쓴다. 호출은 `common.BackendClientConfig`의 `RestClient` 빈으로 한다.
- 경로와 쿼리 값은 URI 변수(`{id}`, `{q}`)로 넘긴다. 문자열로 이어 붙이지 않는다.
- 쓰기 요청은 자동으로 다시 보내지 않는다.
- 대상이 없다는 backend 오류만 404로 보여주고, 나머지 backend 오류는 502로 내린다. 로그에 검색어와 응답 본문을 남기지 않는다.
- 시각은 API의 UTC `Instant`를 `CommonConfig.KST`로 바꿔 보여준다.

## CI가 막는 것

| 도구 | 규칙 |
|---|---|
| Checkstyle | 들여쓰기 4칸, 미사용·와일드카드 import |
| ArchUnit | 도메인 사이 패키지 순환, `LocalDateTime`, 현재 시각 직접 호출, 이름이 `Amount`·`Price`로 끝나는데 `long`·`Long`이 아닌 필드 |
| 템플릿 검사 | 이스케이프하지 않는 출력(`th:utext`, `data-th-utext`, `[(...)]`), 전처리(`__${...}__`) |

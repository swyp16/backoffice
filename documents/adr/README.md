# ADR

트레이드오프가 있었던 백오피스 결정을 남긴다. 서비스(backend)와 같은 규칙은 [backend ADR](https://github.com/swyp16/backend/blob/develop/documents/adr/README.md)을 따른다.

- 한 문서에 결정 하나를 쓴다.
- 새 ADR은 [TEMPLATE.md](TEMPLATE.md)를 복사해 `{번호 4자리}-{영문 제목}.md`로 만들고, 아래 목록에 추가한다.
- 확정한 ADR은 상태 줄 말고는 고치지 않는다. 결정을 바꾸면 새 ADR을 쓰고, 기존 문서의 상태를 `대체됨({새 번호})`으로 바꾼다.

| 번호 | 제목 | 상태 | 이슈 |
|---|---|---|---|
| [0001](0001-thymeleaf-static-css-no-js-build.md) | 화면은 Thymeleaf와 정적 CSS로 만들고, JS 빌드 도구는 두지 않는다 | 제안 | - |

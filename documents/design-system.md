# 디자인 시스템

백오피스 화면은 `src/main/resources/static/css/admin.css`의 토큰과 클래스로 만든다. 색과 간격은 팀 디자인(Figma Hi-fi)의 값이다.

## 규칙

- 색, 글자 크기, 간격, 모서리는 토큰(`var(--...)`)으로만 쓴다. 값을 직접 쓰지 않는다.
- 새 스타일이 필요하면 `admin.css`의 알맞은 절(레이아웃, 컴포넌트)에 클래스로 추가하고 이 문서에 적는다. `style` 속성은 쓰지 않는다.
- 클래스 이름은 화면이 아니라 역할로 짓는다(`.panel`, `.badge`). 상태는 `is-*`로 붙인다(`is-active`, `is-selected`, `is-disabled`).
- 안내 문구는 짧게 쓴다. 예: `문의 없음`, `접근 권한 없음`.

## 토큰

| 분류 | 토큰 | 값 | 쓰는 곳 |
|---|---|---|---|
| 색 | `--color-navy` | `#1f2235` | 상단 바 |
| | `--color-primary` | `#5b4cf0` | 강조 버튼, 배지, 고른 항목 |
| | `--color-primary-soft` | `#efedff` | 고른 메뉴·칩·행, 진행 중 배지 |
| | `--color-background` | `#f7f7fb` | 화면 바탕 |
| | `--color-surface` | `#ffffff` | 카드, 메뉴, 입력칸 |
| | `--color-muted` | `#f2f4f6` | 끝난 상태 배지 |
| | `--color-text` | `#191f28` | 본문 |
| | `--color-text-muted` | `#6b7684` | 보조 글자, 표 머리글 |
| | `--color-text-inverse` | `#ffffff` | 어두운 바탕 위 글자 |
| | `--color-border` | `#e5e8eb` | 테두리, 구분선 |
| | `--color-danger` | `#8a3a62` | 되돌릴 수 없는 동작 버튼(Figma `color/error-text`) |
| 글자 | `--text-xs` ~ `--text-xl` | 12, 14, 15, 17, 20px | 15px이 본문 |
| 간격 | `--space-1` ~ `--space-8` | 4, 8, 12, 16, 20, 24, 32, 48px | |
| 모서리 | `--radius-sm`, `-md`, `-lg`, `-pill` | 8, 10, 12, 999px | 선택 버튼, 입력칸·메뉴, 카드, 버튼·칩·배지 |
| 레이아웃 | `--topbar-height`, `--sidebar-width`, `--panel-width` | 60, 220, 460px | |

## 새 화면 만들기

1. 컨트롤러가 뷰 이름을 상수로 돌려준다.
2. 템플릿은 아래 틀에서 시작한다. 상단 바와 왼쪽 메뉴는 `templates/fragments/layout.html`에 있다.

   ```html
   <!DOCTYPE html>
   <html lang="ko" xmlns:th="http://www.thymeleaf.org">
   <head th:replace="~{fragments/layout :: head('문의 관리')}"></head>
   <body>
   <header th:replace="~{fragments/layout :: topbar}"></header>
   <div class="shell">
       <nav th:replace="~{fragments/layout :: sidebar('inquiries')}"></nav>
       <main class="content">
           <h1>문의 관리</h1>
       </main>
   </div>
   </body>
   </html>
   ```

3. 왼쪽 메뉴에서 그 화면의 `<span class="menu-item is-disabled">`를 링크로 바꾼다. `sidebar`는 지금 화면의 이름(예: `sidebar('members')`)을 받아, 같은 이름의 링크에 `is-active`와 `aria-current="page"`를 붙인다.

   ```html
   <a class="menu-item" th:classappend="${active == 'members'} ? 'is-active'"
      th:aria-current="${active == 'members'} ? 'page'" th:href="@{/members}">회원 관리</a>
   ```

4. 로그인, 권한 없음, 오류처럼 한 줄만 보이는 화면은 레이아웃 없이 `<main class="notice">`에 제목만 둔다.

## 컴포넌트

### 버튼

```html
<button type="submit" class="button is-primary">저장</button>
<button type="submit" class="button is-danger">탈퇴 처리</button>
<button type="reset" class="button">변경 취소</button>
<button type="submit" class="link-button">로그아웃</button>
```

링크도 같은 모양이 필요하면 `<a class="button">`을 쓴다. `is-danger`는 되돌릴 수 없는 동작에만 쓰고, 폼에 확인 체크(`required`)를 함께 둔다.

### 배지와 개수

```html
<span class="badge">관리자 백오피스</span>
<span class="badge is-outline">답변 대기</span>
<span class="badge is-soft">확인 중</span>
<span class="badge is-muted">답변 완료</span>
<span class="count">5</span>
```

상태는 기다림 → `is-outline`, 진행 중 → `is-soft`, 끝남 → `is-muted`로 맞춘다.

### 필터 줄

칩은 쿼리 파라미터를 바꾸는 링크다. 선택은 GET 폼으로 보낸다.

```html
<div class="toolbar">
    <nav class="chips" aria-label="처리 상태">
        <a class="chip is-active" aria-current="true" th:href="@{/inquiries}">전체 6</a>
        <a class="chip" th:href="@{/inquiries(status='WAITING')}">답변 대기 3</a>
    </nav>
    <form method="get" th:action="@{/inquiries}">
        <label class="field-inline">유형
            <select name="type">
                <option value="">전체</option>
            </select>
        </label>
        <button type="submit" class="button">적용</button>
    </form>
</div>
```

### 표

표는 카드 안에 둔다. 상세로 가는 링크는 제목 셀에 두고, 고른 행에 `is-selected`를 붙인다. 행이 없으면 빈 행 하나를 둔다.

```html
<section class="card">
    <table>
        <thead>
        <tr>
            <th scope="col">번호</th>
            <th scope="col">제목</th>
            <th scope="col">상태</th>
        </tr>
        </thead>
        <tbody>
        <tr class="is-selected">
            <td>Q-1035</td>
            <td><a th:href="@{/inquiries(id='Q-1035')}">송금하지 않은 참여자를 바꿨어요</a></td>
            <td><span class="badge is-outline">답변 대기</span></td>
        </tr>
        <tr>
            <td class="empty" colspan="3">문의 없음</td>
        </tr>
        </tbody>
    </table>
</section>
```

### 목록과 상세 패널

`split`은 왼쪽 목록과 오른쪽 패널(`--panel-width`)로 나눈다. 패널은 본문(`panel-body`)과 아래 버튼 줄(`panel-actions`)로 이뤄진다.

```html
<div class="split">
    <section class="card">…표…</section>
    <form class="card panel" method="post" th:action="@{/inquiries/{id}(id=${id})}">
        <div class="panel-body">…</div>
        <div class="panel-actions">
            <button type="reset" class="button">변경 취소</button>
            <button type="submit" class="button is-primary">저장</button>
        </div>
    </form>
</div>
```

### 폼

```html
<fieldset>
    <legend>처리 상태</legend>
    <div class="options">
        <label class="option"><input type="radio" name="status" value="WAITING" checked> 답변 대기</label>
        <label class="option"><input type="radio" name="status" value="CHECKING"> 확인 중</label>
        <label class="option"><input type="radio" name="status" value="ANSWERED"> 답변 완료</label>
    </div>
</fieldset>

<label class="field" for="answer">답변</label>
<textarea id="answer" name="answer" rows="5" maxlength="1000" placeholder="문의자에게 보일 답변을 적어 주세요"></textarea>
<p class="hint">최대 1,000자</p>
```

`options`는 라디오를 버튼처럼 보이게 한다. 키보드로 고를 수 있고, 고른 것에 강조색이 든다. 화면에 보이지 않아야 하는 라벨에는 `sr-only`를 붙인다.

### 표 아래 줄과 페이지

건수는 왼쪽, 페이지 링크는 오른쪽이다. 페이지가 하나면 링크를 두지 않는다. 없는 페이지를 열면 마지막 페이지로 가는 링크를 둔다.

```html
<div class="list-footer">
    <span class="muted">27명</span>
    <nav class="pagination" aria-label="페이지">
        <a href="/members">이전</a>
        <a class="is-active" aria-current="page" href="/members?page=2">2</a>
    </nav>
</div>
```

### 상세 화면

목록으로 돌아가는 링크, 제목 줄, 항목 표(`details`), 절 제목(`section-title`)으로 만든다.

```html
<a class="back-link" th:href="@{/members}">← 회원 목록</a>
<h1 class="title-row">김유나 <span class="badge is-soft">활동</span></h1>
<section class="card">
    <dl class="details">
        <dt>회원 ID</dt>
        <dd class="mono">aB3dE5fG7hJ9</dd>
    </dl>
</section>
<h2 class="section-title">연 펀딩 <span class="badge is-outline">목업</span></h2>
```

안내 목록은 `notes`, 체크 하나는 `check`, ID 같은 고정폭 글자는 `mono`를 쓴다.

### 보조 글자

```html
<p class="muted">Q-1035 · 송금 및 입금 확인 · 11.19 18:47</p>
```

### 긴 글과 안내

줄바꿈이 있는 긴 글(약관 원문)은 `long-text`에 `th:text`로 넣는다. 줄바꿈과 공백이 그대로 보인다. 폼 오류나 놓치면 안 되는 상태는 `alert`로 보인다. 날짜는 `<input type="date">`를 쓴다.

```html
<p class="alert">등록 전에는 회원 가입이 되지 않음</p>
<section class="card">
    <div class="long-text" th:text="${terms.content}">원문</div>
</section>
```
### 문의 목록과 권한 안내

- 목록 너비 확보가 필요하면 `.split.is-proportional`을 사용해 우측 패널이 전체 너비의 40%를 넘지 않게 한다.
- 열이 많은 표는 카드에 `.table-scroll`을 붙여 가로 스크롤을 허용한다.
- 상세 패널 안의 본문과 답변에는 `.long-text.is-muted`를 적용해 줄바꿈을 보존한다.
- 저장 결과와 중복 답변 안내는 `.notice-bar`, 단독 권한 안내의 이동 버튼은 `.notice-actions`를 쓴다.

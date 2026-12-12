# 14-75 문의 관리자 API 연동

[14-75 티켓](https://app.riido.io/FQgoxU6Ezw6TtAwQJuvYl/teams/14/tasks/kSQnTelsvKun6rSPToLTb)과 29번 문의 관리 및 S-8 시안을 기준으로 한다.

**검증 상태** — 백오피스의 `gradlew.bat check`에서 212개 테스트가 통과했다. 문의 목록·상세·답변 등록과 중복 답변 응답은 모의 HTTP 응답으로 검증했다. **실제 API 연동은 대기 중이다.** 확인한 backend `develop`에는 공용 관리자 인증이 있고, `feature/14-74`에는 회원용 문의 API가 있다. 아래 예시는 백오피스가 모의 테스트에서 사용한 임시 계약이다.

## 문의 목록

```http
GET /v1/admin/inquiries?page=0&size=20&status=WAITING&category=TRANSFER HTTP/1.1
Host: backend.example
X-Backoffice-Secret-Key: <secret>
```

```http
HTTP/1.1 200 OK
Content-Type: application/json

{
  "items": [
    {
      "id": "inquiry00001",
      "number": "Q-1035",
      "category": "TRANSFER",
      "title": "송금 내역이 아직 반영되지 않았어요",
      "requesterName": "김*나",
      "createdAt": "2026-12-12T01:00:00Z",
      "status": "WAITING"
    }
  ],
  "totalCount": 1
}
```

- `page`는 API에서 0부터 시작한다. 화면은 1부터 표시하고 페이지당 20건을 요청한다.
- `status`와 `category`는 해당 필터를 선택했을 때만 전송한다. 두 필터를 함께 선택하면 교집합을 반환한다.
- `status`는 `WAITING` 또는 `ANSWERED`다. `category`는 `FUNDING`, `TRANSFER`, `ACCOUNT`, `SERVICE_ERROR`, `OTHER` 중 하나다.
- `totalCount`는 필터 적용 후 전체 건수다. 일치하는 문의가 없으면 `{"items":[],"totalCount":0}`을 반환한다. 페이지 범위만 벗어나면 `items`는 빈 배열이고 `totalCount`는 필터 적용 후 전체 건수를 유지한다.
- `id`는 영문 대소문자와 숫자로 된 12자다. `number`와 `requesterName`은 임시 선택 필드다. 값이 없으면 번호에 `id`, 문의자에 대시를 표시한다. 시각은 UTC로 제공하고, 화면에서 KST로 표시한다.

## 문의 상세

```http
GET /v1/admin/inquiries/inquiry00001 HTTP/1.1
Host: backend.example
X-Backoffice-Secret-Key: <secret>
```

```http
HTTP/1.1 200 OK
Content-Type: application/json

{
  "id": "inquiry00001",
  "number": "Q-1035",
  "category": "TRANSFER",
  "title": "송금 내역이 아직 반영되지 않았어요",
  "requesterName": "김*나",
  "requesterId": "user_0877",
  "createdAt": "2026-12-12T01:00:00Z",
  "status": "WAITING",
  "content": "송금했는데 아직 입금 확인 전으로 표시돼요.",
  "answer": null,
  "answeredAt": null
}
```

`WAITING`이면 `answer`와 `answeredAt`은 모두 `null`이다. `ANSWERED`이면 두 필드에 저장된 답변과 UTC 답변 시각을 반환한다. `requesterId`는 선택 필드다.

## 답변 등록

```http
POST /v1/admin/inquiries/inquiry00001/answer HTTP/1.1
Host: backend.example
X-Backoffice-Secret-Key: <secret>
Content-Type: application/json

{
  "answer": "개설자가 입금 내역을 확인하면 상태가 반영됩니다."
}
```

```http
HTTP/1.1 204 No Content
```

백엔드는 대기 문의에 답변과 답변 시각을 한 번에 저장한다. 다음 상세 조회는 `ANSWERED`와 저장된 값을 반환해야 한다. 답변은 공백만 입력할 수 없으며, 티켓 기준으로 별도의 글자 수 제한은 없다. 백오피스는 저장 성공 후 상세와 목록을 다시 조회한다.

### 중복 답변

```http
HTTP/1.1 409 Conflict
Content-Type: application/problem+json

{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "이미 답변이 등록되었습니다.",
  "instance": "/v1/admin/inquiries/inquiry00001/answer",
  "code": "INQUIRY_ALREADY_ANSWERED"
}
```

동시 요청에서는 최초로 커밋된 답변과 답변 시각을 보존하고, 이후 저장 요청에 위 오류를 반환한다. 백오피스는 HTTP 409와 `code`를 함께 확인해 “이미 답변이 등록되었습니다.”를 표시하고 최신 상세를 다시 읽는다. 저장 요청은 자동으로 재시도하지 않는다.

| HTTP 상태 | ProblemDetail `code` | 백오피스 동작 |
|---|---|---|
| 400 | `BAD_REQUEST` | 답변 등록의 입력 오류를 안내하고 입력값을 유지한다. |
| 404 | `INQUIRY_NOT_FOUND` | 상세 조회 또는 답변 등록 대상이 없음을 404로 표시한다. |
| 409 | `INQUIRY_ALREADY_ANSWERED` | 안내 후 최신 상세에서 기존 답변을 표시한다. |

## 실제 환경에서 확인할 항목

- API 경로, HTTP 메서드, 응답 스키마와 오류 코드를 확정한다. 두 필터의 교집합, 작성일·ID 최신순, 범위 밖 페이지를 검증한다.
- 번호와 마스킹된 문의자 표시명, 문의자 ID 제공 여부를 확인한다. 상태별 건수와 메뉴 배지의 집계 범위와 제공 방법을 확정한다. 현재 목록의 건수는 필터가 적용된 API 응답을 사용한다.
- 공용 관리자 클라이언트의 `X-Backoffice-Secret-Key` 인증과 운영자 로그인 및 CSRF 흐름을 확인한다. S-8 고객지원 버튼의 목적지는 팀에서 확인한다.
- 두 운영자의 동시 등록에서 최초 답변만 저장되고 후속 요청이 409로 거절되는지 확인한다. 등록 후 회원용 문의 상세와 백오피스 목록에 저장 결과가 반영되는지도 확인한다.
- `확인 중` 추가 여부와 답변 없이 상태만 변경하는 동작은 팀 확인 사항이다.

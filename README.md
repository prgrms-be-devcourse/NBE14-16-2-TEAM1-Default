# 링크서랍 (LinkDrawer)

흩어진 링크를 서랍별로 모아 두면, AI 비서가 정리·검색·브리핑·할 일 제안까지 대신 해 주는 개인 링크 관리 서비스.

데브코스 웹 백엔드 14기 16회차 · 2차 프로젝트 TEAM1

## 폴더 구조

```
LinkProject/
├── back/                  Spring Boot 백엔드 (IntelliJ)
│   └── rule-config/       네이버 Checkstyle 규칙, IntelliJ 포매터
├── front/                 Next.js 프론트엔드
├── .github/               이슈·PR 템플릿, GitHub Actions(CI)
├── .claude/skills/        프론트엔드 AI 에이전트 스킬
├── .husky/                커밋 훅 (커밋 메시지·린트 검사)
├── commitlint.config.mjs  커밋 메시지 규칙
├── lint-staged.config.mjs 커밋 직전 검사 대상
└── .editorconfig          에디터 기본값 (back 탭, front 2칸)
```

## 처음 받았을 때 (한 번만)

```bash
npm install            # 최상위에서. 커밋 훅(Husky)이 켜진다
cd front && npm install
```

IntelliJ: Settings → Editor → Code Style → Java → 톱니바퀴 → Import Scheme → `back/rule-config/naver-intellij-formatter.xml`

**줄바꿈(LF)** — 모든 텍스트 파일은 LF로 받는다. 최상위 `.gitattributes`가 OS·Git 설정과 관계없이 정해 주므로 따로 할 일은 없다. (네이버 Checkstyle은 CRLF가 있으면 `newline-lf` 경고로 빌드가 실패한다)

`.gitattributes`가 들어오기 전에 Windows에서 받아 Checkstyle이 `Line must end with LF, not CRLF`로 실패하면, 최상위에서 한 번만 다시 받는다. 커밋하지 않은 변경이 있으면 먼저 커밋하거나 stash한다.

```bash
git rm -r --cached . -q && git reset --hard
```

## 기술 스택

| 구분 | 내용 |
|---|---|
| back | Java 25, Spring Boot 4.2.1, Gradle 9.9.4, Spring Web MVC, Spring Data JPA, Validation, H2, Lombok, DevTools, springdoc-openapi 3.3.0, Checkstyle 14.5.0 |
| front | Next.js 16, React 19, TypeScript, Tailwind CSS 4, ESLint, Prettier |

## 실행 방법

### back

IntelliJ에서 **`back` 폴더를 열면** Gradle 프로젝트로 인식된다. JDK는 25를 선택한다.

```bash
cd back
./gradlew bootRun      # 서버 실행 (http://localhost:8080)
./gradlew test         # 테스트
./gradlew build        # 컴파일 + 테스트 + Checkstyle (CI와 같음)
./gradlew checkstyleMain  # 네이버 컨벤션 검사만
```

- 프로필: 지정하지 않으면 `local`(H2 메모리 DB). 공통 설정은 `application.yml`, 환경별 설정은 `application-{프로필}.yml`
- JWT 서명 키: 환경변수 `JWT_SECRET`(32바이트 이상). `local`에서는 비워 두면 서버를 켤 때마다 임의의 키를 만들므로 설정하지 않아도 된다. 다른 프로필에서 비어 있으면 서버가 켜지지 않는다
- 관리자 계정: 환경변수 `ADMIN_EMAIL`, `ADMIN_PASSWORD`를 넣으면 서버를 켤 때 관리자 1명을 만든다. 규칙은 회원가입과 같고, 관리자가 이미 있으면 아무것도 하지 않는다. 규칙에 맞지 않거나 그 이메일로 가입한 회원이 있으면 서버가 종료된다. 둘 다 비우면 만들지 않으므로 로컬에서는 설정하지 않아도 된다. **비밀번호는 저장소에 올리지 않는다**
- 토큰 비밀키: 환경변수 `TOKEN_SECRET`(32바이트 이상). Refresh Token을 해시하고, 수신 거부 링크 같은 서명 토큰을 만들 때 쓴다. 값을 바꾸면 모든 회원이 다시 로그인해야 하고 이전 수신 거부 링크도 쓸 수 없다. 비워 뒀을 때의 동작은 `JWT_SECRET`과 같고, 두 값은 서로 다르게 정한다
- 프론트 주소(CORS): 환경변수 `FRONTEND_ORIGINS`. `https://example.com`처럼 경로와 끝의 `/` 없이 넣고, 여러 개면 쉼표로 나눈다. `local`에서는 설정하지 않아도 `http://localhost:3000`을 허용한다. 다른 프로필에서 비어 있으면 서버가 켜지지 않는다. 로그인 쿠키를 주고받으려면 프론트는 요청에 `credentials: 'include'`를 넣고, 배포할 때 프론트와 API가 같은 사이트(예: `example.com`과 `api.example.com`)여야 한다
- 메일 계정: 환경변수 `MAIL_HOST`, `MAIL_PORT`(기본 587), `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`(보내는 주소). `local`과 `test`에서는 메일을 보내지 않고 로그에 남기므로 설정하지 않아도 된다. `prod`에서 `MAIL_PORT`를 뺀 값이 하나라도 비어 있으면 서버가 켜지지 않는다
- 소셜 로그인: 환경변수 `KAKAO_CLIENT_ID`(REST API 키), `KAKAO_CLIENT_SECRET`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`. 넣지 않아도 서버는 켜지고, 그 서비스의 로그인만 40118로 실패한다. 값은 저장소에 올리지 않는다
  - 카카오·구글 개발자 사이트에 콜백 주소 `http://localhost:8080/api/auth/oauth2/kakao/callback`, `http://localhost:8080/api/auth/oauth2/google/callback`을 등록한다. 카카오는 동의항목에서 닉네임과 이메일을 필수 동의로 설정한다. 이메일은 비즈 앱만 설정할 수 있으므로 **앱 > 일반 > 비즈니스 정보**에서 개인 개발자 비즈 앱으로 먼저 바꾼다. 이메일을 받지 못하면 40019다
  - 배포할 때는 `API_ORIGIN`에 서버 주소를 `https://api.example.com`처럼 넣고, 그 주소로 콜백 주소를 등록한다. 로그인이 끝나면 `FRONTEND_ORIGINS`의 첫 번째 주소로 돌아간다
- 시간대: KST(Asia/Seoul)
- Swagger UI: http://localhost:8080/swagger-ui.html
- H2 콘솔: http://localhost:8080/h2-console (JDBC URL `jdbc:h2:mem:linkproject`)

### front

```bash
cd front
npm install
npm run dev            # 개발 서버 (http://localhost:3000)
npm run format         # Prettier로 정리
npm run lint           # ESLint (경고 0개여야 통과)
npm run typecheck      # 타입 검사
```

## 백엔드 패키지 구조

```
com.linkproject
├── global
│   ├── response   ApiResponse, PageResponse
│   ├── error      ErrorCode, CommonErrorCode, BusinessException
│   ├── entity     BaseTimeEntity, BaseCreatedTimeEntity, Color(서랍·태그 색상)
│   ├── security   AuthMember, LoginMember
│   ├── token      TokenHasher(토큰·인증번호 해시), SignedTokenProvider(복구·수신 거부 토큰)
│   └── config     JpaAuditingConfig, SchedulingConfig, SecurityConfig, SpringDocConfig
├── auth        우경빈   (에러 코드 15~19)
├── member      우경빈   (10~14)
├── collection  김채운   (20~29)
├── link        강민지   (30~39) 검색은 오세찬
├── reminder    오세찬   (40~49) 읽음·마감일·알림
├── briefing    오세찬   (40~49)
├── ai          김채운   링크 자동 보강 (페이지 가져오기, 제목 채우기)
├── tag         김채운   (80~89)
└── admin       김채운·우경빈 (90~99) 관리자 계정 생성·정지는 우경빈
```

## 공통 코드 사용법

응답 형식과 에러 코드는 팀 API 명세 "1. 공통 규칙"을 따른다.

**응답** — 성공 code는 항상 200, 실패는 5자리 에러 코드

```java
return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(linkDetail)); // 생성: HTTP 201
return ResponseEntity.ok(ApiResponse.ok(linkDetail));                               // 조회·수정: HTTP 200
return ResponseEntity.ok(ApiResponse.ok());                                         // 삭제: HTTP 200, content null
return ResponseEntity.ok(ApiResponse.ok(PageResponse.from(page, LinkSummary::from))); // 목록
```

**에러 코드** — 자기 패키지에 `ErrorCode`를 구현한 enum을 만들고, 번호대를 지킨다 (code = HTTP 상태 3자리 + 도메인 번호 2자리)

```java
public enum LinkErrorCode implements ErrorCode {
    LINK_NOT_FOUND(HttpStatus.NOT_FOUND, 40430, "링크를 찾을 수 없습니다.");
    // httpStatus, code, message 필드와 getter 구현은 CommonErrorCode 참고
}
```

**예외** — 서비스에서 던지면 전역 예외 처리기가 응답으로 바꾼다

```java
throw new BusinessException(LinkErrorCode.LINK_NOT_FOUND);
throw BusinessException.withMessage(AuthErrorCode.RESEND_LIMIT_EXCEEDED, "10시 30분 이후에 다시 요청해 주세요."); // 문구를 직접 넣는 경우
throw new BusinessException(CommonErrorCode.INVALID_INPUT, new FieldErrorsContent(fieldErrors)); // 입력값 검증 실패를 직접 던지는 경우
```

**엔티티** — created_at·updated_at이 있으면 `BaseTimeEntity`, created_at만 있으면 `BaseCreatedTimeEntity`를 상속한다. 수정일을 직접 기록하는 `Link`는 상속하지 않는다.

**로그인 회원** — Controller 파라미터에 `@LoginMember AuthMember`를 붙이면 로그인 회원의 ID와 역할을 받는다. 권한 확인은 Service에서 memberId로 한다.

```java
@GetMapping("/api/links/{linkId}")
public ResponseEntity<ApiResponse<LinkDetail>> detail(@LoginMember AuthMember member, @PathVariable Long linkId) {
    return ResponseEntity.ok(ApiResponse.ok(linkService.getDetail(member.memberId(), linkId)));
}
```

- 가입·로그인·토큰 재발급·로그아웃·Swagger·H2 콘솔 외의 모든 API는 토큰이 필요하다. 토큰 없이 부르면 Controller에 오기 전에 401로 막히므로 `member`가 null인지 확인하지 않아도 된다. 새 공개 API는 `SecurityConfig`의 `PUBLIC_PATHS`에 추가한다.
- 토큰은 로그인해서 받고, 이후 요청의 `Authorization` 헤더에 넣는다. 30분 동안 쓸 수 있고, 로컬 서버를 다시 켜면 가입부터 다시 해야 한다 (H2 메모리 DB).

```http
POST /api/auth/signup   {"email": "user@example.com", "password": "Password1!", "nickname": "링크왕"}
POST /api/auth/login    {"email": "user@example.com", "password": "Password1!"}
→ {"code": 200, "message": null, "content": {"accessToken": "eyJ..."}}

GET /api/collections/1/links
Authorization: Bearer eyJ...
```

| 상황 | HTTP | code |
|---|---|---|
| 토큰 없음 | 401 | 40100 `UNAUTHORIZED` |
| 만료된 토큰 | 401 | 40101 `TOKEN_EXPIRED` |
| 위조·형식 오류, 없는 회원 | 401 | 40102 `INVALID_TOKEN` |
| 탈퇴 유예 중인 회원 | 403 | 40316 `WITHDRAWAL_PENDING` |
| 정지된 회원 | 403 | 40315 `USER_SUSPENDED` |
| 권한 없음 | 403 | 40300 `FORBIDDEN` |

**소셜 로그인** — 프론트는 `fetch`가 아니라 화면 이동으로 `/api/auth/oauth2/kakao`(또는 `google`)를 연다. 끝나면 프론트의 `/oauth/callback`으로 돌아온다. 주소에 `error`가 없으면 성공이므로 `POST /api/auth/refresh`로 Access Token을 받고, 있으면 그 에러 코드로 안내한다.

**토큰 재발급** — Access Token이 만료되면(40101) `POST /api/auth/refresh`로 새로 받는다. 본문은 없고, 로그인할 때 받은 `refreshToken` 쿠키(7일)를 브라우저가 자동으로 보낸다.

| 상황 | HTTP | code | 클라이언트가 할 일 |
|---|---|---|---|
| 성공 | 200 | 200 | 새 `accessToken`으로 바꾼다. 쿠키는 자동으로 바뀐다 |
| 쿠키 없음, 만료·미등록 | 401 | 40116 `INVALID_REFRESH_TOKEN` | 로그인 화면으로 보낸다 |
| 이미 쓴 토큰 | 401 | 40117 `REFRESH_TOKEN_REUSED` | 모든 기기에서 로그아웃됐다. 로그인 화면으로 보낸다 |
| 탈퇴 유예 중인 회원 | 403 | 40316 `WITHDRAWAL_PENDING` | 계정을 복구할지 묻는다 |
| 정지된 회원 | 403 | 40315 `USER_SUSPENDED` | 정지 안내를 보여 준다 |

- Refresh Token은 한 번만 쓸 수 있다. 같은 토큰으로 동시에 두 번 부르면 탈취로 보고 로그아웃시키므로, 프론트는 **재발급 요청을 하나만 보내고** 나머지 요청은 그 결과를 기다리게 한다. 여러 탭을 여는 경우도 같다.
- 로그인은 기기(브라우저)마다 따로 유지된다.
- 로그인이 40316이면 탈퇴 유예 중인 회원이다. 복구할지 묻고 같은 이메일과 비밀번호로 `POST /api/auth/restore`를 부르면, 계정을 되살리고 로그인과 같은 토큰을 준다. 30일이 지났거나 이미 복구된 계정이면 40014다. 복구 응답을 받지 못해 다시 눌렀다가 40014가 오면 이미 복구됐을 수 있으니 로그인을 다시 시도한다.
- 로그아웃(`POST /api/auth/logout`)은 현재 기기에서만 된다. 쿠키가 없거나 이미 로그아웃했어도 200이다. Access Token은 만료될 때까지(최대 30분) 쓸 수 있으므로 프론트에서 버린다.
- 회원의 모든 기기를 로그아웃시킬 때는 `RefreshTokenService.deleteAll(memberId)`를 쓴다.
- 로그인 회원이 필요한 API를 테스트하는 방법은 [테스트 작성법](#테스트-작성법)을 본다.
- 비밀번호는 `PasswordEncoder`(BCrypt) 빈으로 해시한다.

**Swagger** — http://localhost:8080/swagger-ui.html

1. `Auth`의 회원가입, 로그인을 차례로 실행한다 (Try it out → Execute).
2. 로그인 응답의 `accessToken` 값을 복사한다.
3. 오른쪽 위 **Authorize**에 토큰만 붙여 넣는다. `Bearer `는 자동으로 붙는다.
4. 자물쇠가 있는 API를 실행한다. 401(40101)이 나오면 토큰이 만료된 것이므로 다시 로그인한다.

API를 만들 때 자물쇠와 아래 응답은 자동으로 붙으므로 Controller에 적지 않는다. 같은 HTTP 상태를 직접 적으면 그 예시는 그대로 두고, 빠진 공통 예시만 옆에 추가된다.

| 자동으로 붙는 응답 | 대상 |
|---|---|
| 400 (40000) | 요청 본문이 있는 API |
| 401 (40100·40101·40102), 403 (40315·40316) | `PUBLIC_PATHS`에 없는 API |
| 403 (40300) | `/api/admin/**` |

직접 적는 것은 `@Tag`, `@Operation(summary)`, 도메인 에러(404·409 등)의 예시다. `@Tag` 이름은 Auth, Member, Collection, Link, Reminder, Todo, Agent, Briefing, Admin 중에서 쓴다. (`SpringDocConfig`)

## 테스트 작성법

테스트 공통 도구는 `back/src/test/java/com/linkproject/global/support`에 있다.

**Repository 테스트** — `@RepositoryTest`를 붙인다. `@DataJpaTest`에 JPA Auditing 설정을 더한 것이라 created_at이 채워진다.

```java
@RepositoryTest
class MemberRepositoryTest {

    @Autowired
    private MemberRepository memberRepository;

    @Test
    void 저장하면_created_at이_채워진다() {
        Member member = memberRepository.save(Member.create("user@example.com", "encoded", "링크왕"));

        assertThat(member.getCreatedAt()).isNotNull();
    }
}
```

**Controller 테스트** — `TestMembers`로 회원과 기본 서랍을 만들고, 요청에 `loginAs(회원)`을 붙인다. 진짜 토큰을 `Authorization` 헤더에 넣으므로 JWT 인증 필터를 그대로 거친다. `TestMembers`는 `@SpringBootTest`에서 주입받는다.

```java
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LinkControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestMembers testMembers;

    @Autowired
    private LinkService linkService;

    @Test
    void 내_링크_상세를_조회한다() throws Exception {
        Member me = testMembers.create(); // 닉네임을 정하려면 create("지민")
        Long linkId = linkService.create(me.getId(),
            new LinkCreateRequest("https://spring.io/blog", null, null, null, null)).linkId();

        mockMvc.perform(get("/api/links/{linkId}", linkId).with(testMembers.loginAs(me)))
            .andExpect(status().isOk());
    }
}
```

**남의 데이터는 404** — 회원을 두 명 만들고 다른 회원으로 로그인한다.

```java
Member me = testMembers.create();
Member other = testMembers.create();
Long linkId = linkService.create(me.getId(),
    new LinkCreateRequest("https://spring.io/blog", null, null, null, null)).linkId();

mockMvc.perform(get("/api/links/{linkId}", linkId).with(testMembers.loginAs(other)))
    .andExpect(status().isNotFound())
    .andExpect(jsonPath("$.code").value(40430));
```

- `@LoginMember`를 쓰지 않는 테스트는 클래스에 `@WithMockUser`만 붙여도 된다.
- 관리자 API는 `testMembers.createAdmin()`으로 만든 회원으로 로그인해서 테스트한다.
- 정지 회원은 아직 만들 수 없고 #51에서 추가한다.

## 브랜치·협업 규칙

팀 노션의 "깃 컨벤션"과 "협업 규칙"을 따른다.

- `main`: 배포 브랜치 (직접 push 금지)
- `develop`: 개발 통합 브랜치. 작업 브랜치는 `develop`에서 따고 `develop`으로 PR
- 작업 브랜치: 기능 `feat/*`, 버그 수정 `fix/*` (이름 형식은 깃 컨벤션 참고)
- Issue 작성 → 브랜치 생성 → 커밋 → PR(템플릿, 리뷰어 전체) → CI 통과 + 2명 이상 승인 → Squash and merge

## 컨벤션 자동 검사

| 언제 | 무엇을 | 도구 |
|---|---|---|
| 커밋 직전 | 바뀐 프론트엔드 파일에 `eslint --fix`, `prettier --write`. 경고가 하나라도 있으면 커밋 실패 | Husky + lint-staged |
| 커밋 메시지 작성 시 | 형식 `[이슈번호] type: 제목` (제목 50자 이내). 틀리면 커밋 실패 | commitlint |
| PR을 열거나 push할 때 | 백엔드: 빌드·테스트·Checkstyle / 프론트엔드: 포맷·린트·타입 검사·빌드 / PR 제목 형식 | GitHub Actions |

**커밋 메시지**

```
[#12] feat: 링크 추가 API 구현

본문 (무엇을, 왜)

Refs: HUB-TASK-12
```

type: `feat` 새 기능 · `fix` 버그 수정 · `refactor` 리팩토링 · `style` 포맷 · `docs` 문서 · `test` 테스트 · `chore` 세팅·자잘한 변경 · `build` 빌드·외부 종속성

Squash and merge를 하면 **PR 제목이 커밋 메시지가 되므로**, PR 제목도 같은 형식으로 쓴다.

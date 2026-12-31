# 백엔드

맨 위의 `CLAUDE.md`를 함께 지킨다. 구조의 기준은 `docs/20-이벤트스토밍과백엔드구조.md`다.

## 백엔드 구조 [결정, 2026-12-28]
- 수업 17장의 구조로 만들고, 이미 만든 기능도 모두 옮긴다. 진행은 `docs/20` 9장과 #160에 있다.
- 옮긴 컨텍스트는 `presentation`, `application`, `domain`, `infrastructure`로 만든다. 본보기는 `settlement`다. **아직 옮기지 않은 컨텍스트는 지금 있는 모양대로 만든다.**
- `domain`은 Spring, JPA, HTTP를 모른다. 규칙은 여기에 두고 DB 없이 시험한다.
- 옮긴 컨텍스트에서는 다른 컨텍스트에 Port로 묻고 이벤트로 알린다. 남의 표를 읽지도 고치지도 않는다.
- 함께 저장돼야 하면 `@EventListener`, 저장이 끝난 뒤에 할 일이면 `@TransactionalEventListener`로 듣는다. `@Async`는 먼저 묻는다.
- `docs/20`에 없는 이벤트나 컨텍스트가 필요하면 먼저 묻는다. 반응하는 곳이 없는 이벤트는 클래스로 만들지 않는다.
- 옮기는 PR은 컨텍스트 하나만 다룬다. API, 표, 검사 순서, 격리 수준, 잠금 순서, 있던 시험의 기대값을 바꾸지 않는다.

## Flyway
- 표는 Flyway로만 바꾼다. 합쳐진 `V` 파일은 고치지 않고 새 파일을 더한다.
- 새 `V` 번호는 `bash backend/next-v.sh`로 맞춘다. 번호를 말로 정하거나 미리 맡아 두지 않는다 (docs/16 5장). 초기 데이터의 번호를 미리 비워 두지 않는다. `outOfOrder`를 켜지 않는다.

## 시험
- 시험 클래스마다 PostgreSQL을 새로 켜지 않는다. 켜는 시간이 CI의 대부분이다.
- 클래스에 `@Transactional`이 있고 모두 되돌리면 `@Import(SharedDb.class)`를 쓴다. 정말 저장하거나 설정이 다르면 `CopiedDb`를 쓴다.

## 확인하기
- 구조만 빨리 볼 때: `./gradlew test --tests com.rethere.ArchitectureTest`. DB와 Docker가 없어도 된다.
- 올리기 전에: `./gradlew build`. Docker가 켜져 있어야 한다.
- 컨텍스트를 옮기면 `ArchitectureTest`의 `MOVED_FOLDERS`로 옮겨 적는다. `WAITING`에 있는 폴더는 계층을 검사하지 않고 통과한다. 어디에도 없는 폴더가 생기면 실패한다.
- SQL로 남의 표를 읽거나 고치는 것은 검사가 잡지 못한다. 직접 본다.

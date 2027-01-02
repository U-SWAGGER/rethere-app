import { SearchBox } from '@/features/search';
import { Button, ButtonLink, Notice } from '@/shared/ui';
import { useSearch } from '../model/useSearch';
import Idle from './Idle';
import Results from './Results';
import styles from './Search.module.css';

// 찾기
export function Search() {
  const s = useSearch();
  const { q, result, failed } = s;
  const none = result && result.works.length + result.places.length === 0;

  return (
    <div className={styles.page}>
      <title>{q ? `‘${q}’ 찾기 | Re:There` : '찾기 | Re:There'}</title>
      <SearchBox label="작품이나 장소 이름" placeholder="작품이나 장소 이름" value={q} onSubmit={s.go} autoFocus={!q} />
      <h1 className={q ? styles.hidden : undefined}>무엇을 찾고 있나요?</h1>
      {!q && <Idle onPick={s.go} />}
      {q && failed && (
        <div className={styles.notice}>
          <Notice alert title="찾지 못했어요" action={<Button onClick={s.retry}>다시 찾기</Button>}>
            잠시 뒤에 다시 해 주세요.
          </Notice>
        </div>
      )}
      {q && !failed && !result && (
        <p className={styles.wait} role="status">
          찾는 중이에요
        </p>
      )}
      {/* 촬영지 찾기 요청(#64) 단추는 중간발표 뒤에 붙인다 [결정, 2026-12-28] */}
      {!failed && none && (
        <div className={styles.notice}>
          <Notice title={`‘${q}’ 촬영지는 아직 등록되지 않았어요`} action={<ButtonLink to="/works">작품 모두 보기</ButtonLink>}>
            띄어쓰기나 이름을 바꿔 찾아보거나, 작품 목록에서 둘러보세요.
          </Notice>
        </div>
      )}
      {!failed && result && !none && <Results s={s} result={result} />}
    </div>
  );
}

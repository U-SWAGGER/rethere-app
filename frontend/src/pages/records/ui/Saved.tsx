import { useEffect, useRef, useState } from 'react';
import type { SavedPlace } from '@/entities/list';
import { Button, ButtonLink, Chips, ConfirmDialog, Icon, Notice } from '@/shared/ui';
import { useSavedLists } from '../model/useSavedLists';
import ListDialog from './ListDialog';
import styles from './Saved.module.css';
import SavedRow from './SavedRow';

// 내 기록의 저장한 곳
export function Saved() {
  const { view, failed, load, reload, show, note, removePlace, removeList } = useSavedLists();
  // 목록에 넣을 장소. 'new'면 새 목록만 만든다
  const [dialog, setDialog] = useState<SavedPlace | 'new'>();
  const [asking, setAsking] = useState(false);
  const said = useRef<HTMLParagraphElement>(null);
  // 지우면 누른 단추가 사라지므로 키보드의 위치를 결과로 옮긴다
  useEffect(() => {
    if (note && !note.error) said.current?.focus();
  }, [note]);

  if (!view)
    return failed ? (
      <Notice alert title="저장한 곳을 불러오지 못했어요" action={<Button onClick={load}>다시 불러오기</Button>}>
        잠시 뒤에 다시 시도해 주세요.
      </Notice>
    ) : (
      <p role="status" className={styles.wait}>
        불러오고 있어요.
      </p>
    );

  const { all, named, list, places } = view;
  return (
    <>
      <div className={styles.bar}>
        <Chips
          label="목록"
          options={[
            { value: '', label: `전체 ${all.placeIds.length}` },
            ...named.map((l) => ({ value: String(l.id), label: `${l.name} ${l.placeIds.length}` })),
          ]}
          value={list ? String(list.id) : ''}
          onChange={(id) => show(Number(id))}
        />
        <div>
          <button type="button" onClick={() => setDialog('new')}>
            <Icon name="plus" size={18} />새 목록
          </button>
          {list && (
            <button type="button" onClick={() => setAsking(true)}>
              이 목록 지우기
            </button>
          )}
        </div>
      </div>
      <p ref={said} role="status" tabIndex={-1} className={styles.note} data-error={note?.error}>
        {note?.text}
      </p>
      {places.length > 0 ? (
        <ul className={styles.list}>
          {places.map((p) => (
            <SavedRow key={p.placeId} place={p} onList={() => setDialog(p)} onRemove={() => removePlace(p.placeId)} />
          ))}
        </ul>
      ) : list ? (
        <Notice title="이 목록은 비어 있어요">‘전체’에서 장소의 ‘목록에 넣기’를 누르면 여기에 모여요.</Notice>
      ) : (
        <Notice
          title="저장한 곳이 없어요"
          action={
            <ButtonLink look="ink" to="/works">
              작품 둘러보기
            </ButtonLink>
          }
        >
          마음에 드는 장소에서 저장을 누르면 여기에 모여요.
        </Notice>
      )}
      {dialog && (
        <ListDialog
          place={dialog === 'new' ? undefined : dialog}
          lists={named}
          reload={reload}
          onCreated={show}
          onClose={() => setDialog(undefined)}
        />
      )}
      {asking && list && (
        <ConfirmDialog
          title={`‘${list.name}’ 목록을 지울까요?`}
          text="목록만 지워지고 저장한 곳은 그대로 남아요."
          action="지우기"
          onConfirm={() => removeList(list.id)}
          onClose={() => setAsking(false)}
        />
      )}
    </>
  );
}

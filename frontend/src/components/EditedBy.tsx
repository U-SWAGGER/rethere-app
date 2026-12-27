import { useEffect, useState } from 'react';
import type { TripDetail } from '../api';
import { ago } from '../dates';

// 예: 10분 전 지은 님이 고쳤어요. 열어 두면 시간이 저절로 바뀐다.
// 고친 적이 없어도 자리를 비워 둔다. 처음 고칠 때 줄이 생기면 단추가 밀려 잘못 누른다
export default function EditedBy({ edited }: Pick<TripDetail, 'edited'>) {
  const [, tick] = useState(0);
  useEffect(() => {
    const timer = setInterval(() => tick((n) => n + 1), 30_000);
    return () => clearInterval(timer);
  }, []);
  const who = edited?.me ? '내가' : edited?.name ? `${edited.name} 님이` : '탈퇴한 일행이';
  return (
    <p className="cap" style={{ marginTop: '4px', overflowWrap: 'anywhere' }}>
      {edited ? `${ago(edited.at)} ${who} 고쳤어요` : '\u00a0'}
    </p>
  );
}

import { useEffect, useState } from 'react';
import { worksOf } from '@/entities/review';
import { useAuth } from '@/entities/user';
import { api, ApiError } from '@/shared/api';
import type { MyReview } from '@/shared/api';

// 내가 쓴 리뷰와 작품으로 거르기
export function useBeen() {
  const { openLogin } = useAuth();
  const [list, setList] = useState<MyReview[]>();
  const [failed, setFailed] = useState(false);
  const [picked, pick] = useState(0);
  const [note, setNote] = useState<{ text: string; error?: boolean }>();

  const load = () => {
    setFailed(false);
    api<MyReview[]>('/api/me/reviews').then(setList, () => setFailed(true));
  };
  useEffect(load, []);

  const remove = async (id: number) => {
    setNote(undefined);
    try {
      await api(`/api/reviews/${id}`, 'DELETE');
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 0;
      if (status === 401) return openLogin('로그인이 풀렸어요. 다시 로그인해 주세요.');
      // 다른 창에서 이미 지웠으면 404다
      if (status !== 404) return setNote({ text: '지우지 못했어요. 잠시 뒤에 다시 눌러 주세요.', error: true });
    }
    setList((old) => old?.filter((r) => r.id !== id));
    setNote({ text: '리뷰를 지웠어요.' });
  };

  const all = list ?? [];
  const works = worksOf(all);
  // 고른 작품의 마지막 리뷰를 지우면 전체로 돌아간다
  const workId = works.some((w) => w.id === picked) ? picked : 0;
  const shown = workId ? all.filter((r) => r.works.some((w) => w.id === workId)) : all;
  return { list, failed, load, works, workId, pick, shown, note, remove };
}

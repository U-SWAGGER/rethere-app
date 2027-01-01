import { useEffect, useState } from 'react';
import { api, ApiError } from '@/shared/api';
import type { WorkDetail } from '@/shared/api';

/** 작품 하나와 그 촬영지를 불러온다 */
export function useWork(workId: string) {
  const [work, setWork] = useState<WorkDetail>();
  const [failure, setFailure] = useState<'missing' | 'error'>();
  const [tries, setTries] = useState(0);

  useEffect(() => {
    let old = false;
    setFailure(undefined);
    api<WorkDetail>(`/api/works/${encodeURIComponent(workId)}`)
      .then((found) => !old && setWork(found))
      // 번호가 아닌 주소는 400이다. 없는 작품과 똑같이 다룬다
      .catch((e) => !old && setFailure(e instanceof ApiError && [400, 404].includes(e.status) ? 'missing' : 'error'));
    return () => {
      old = true;
    };
  }, [workId, tries]);

  return { work, failure, retry: () => setTries((n) => n + 1) };
}

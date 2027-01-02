import { useState } from 'react';
import type { ReactNode } from 'react';
import { useAsMember } from '@/entities/user';
import { ReportDialog } from './ReportDialog';
import type { Target } from './ReportDialog';

/** 여는 함수와 창. 창은 부르는 쪽이 화면에 그린다 */
export function useReport(): [(target: Target) => void, ReactNode] {
  const asMember = useAsMember();
  const [target, setTarget] = useState<Target>();
  return [
    (next) => asMember(() => setTarget(next), 'reviewId' in next ? '리뷰를 신고하려면' : '수정을 요청하려면'),
    target && <ReportDialog target={target} onClose={() => setTarget(undefined)} />,
  ];
}

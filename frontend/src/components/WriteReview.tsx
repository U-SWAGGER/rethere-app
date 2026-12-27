import { useNavigate } from 'react-router';
import { useAuth } from '../auth';

// 장소 상세에서 리뷰 쓰기를 연다. 위치를 공개하지 않는 곳에는 붙이지 않는다. 서버도 받지 않는다
export default function WriteReview({ placeId }: { placeId: number }) {
  const { me, openLogin } = useAuth();
  const navigate = useNavigate();
  const start = () => {
    if (me?.joined) navigate(`/places/${placeId}/review`);
    else if (me) navigate('/join');
    else openLogin();
  };
  return (
    <button type="button" className="btn sec2" style={{ marginTop: '14px' }} onClick={start}>
      방문 기록 남기기
    </button>
  );
}

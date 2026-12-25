import { useNavigate } from 'react-router';
import { useAuth } from '../auth';
import Preparing from './Preparing';

// 내 정보는 #22에서 만든다. 지금은 PC에서 로그아웃할 곳이 여기뿐이다
export default function MyInfo() {
  const { me, logout } = useAuth();
  const navigate = useNavigate();
  return (
    <>
      <Preparing title="내 정보" />
      {me && (
        <div className="wrap" style={{ paddingTop: '24px' }}>
          <button type="button" className="btn sec2" onClick={() => logout().then(() => navigate('/'))}>
            로그아웃
          </button>
        </div>
      )}
    </>
  );
}

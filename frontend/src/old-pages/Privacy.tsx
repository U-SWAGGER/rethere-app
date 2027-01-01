import { PrivacyText } from '@/widgets/legal';

// 옛 화면. 글은 widgets/legal에 있다
export default function Privacy() {
  return (
    <div className="wk wrap rule legal">
      <title>개인정보 처리방침 | Re:There</title>
      <h1>개인정보 처리방침</h1>
      <PrivacyText />
    </div>
  );
}

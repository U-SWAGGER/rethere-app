import { TermsText } from '@/widgets/legal';

// 옛 화면. 글은 widgets/legal에 있다
export default function Terms() {
  return (
    <div className="wk wrap rule legal">
      <title>이용약관 | Re:There</title>
      <h1>이용약관</h1>
      <TermsText />
    </div>
  );
}

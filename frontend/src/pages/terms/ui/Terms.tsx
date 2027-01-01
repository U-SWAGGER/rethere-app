import { ProsePage } from '@/shared/ui';
import { TermsText } from '@/widgets/legal';

// 이용약관. 글은 가입 화면과 함께 쓴다
export const Terms = () => (
  <ProsePage title="이용약관">
    <TermsText />
  </ProsePage>
);

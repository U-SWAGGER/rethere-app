import { ProsePage } from '@/shared/ui';
import { PrivacyText } from '@/widgets/legal';

// 개인정보 처리방침. 글은 가입 화면과 함께 쓴다
export const Privacy = () => (
  <ProsePage title="개인정보 처리방침">
    <PrivacyText />
  </ProsePage>
);

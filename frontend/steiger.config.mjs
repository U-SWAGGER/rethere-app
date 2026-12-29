import fsd from '@feature-sliced/steiger-plugin';
import { defineConfig } from 'steiger';

// FSD의 import 규칙을 본다: npm run fsd. 규칙은 docs/21에 있다.
// 레이어 밖의 파일은 보지 않아서, 옮기지 않은 코드도 통과한다. 그것은 test/structure.test.ts가 본다
export default defineConfig([
  ...fsd.configs.recommended,
  {
    rules: {
      // "한 곳에서만 쓰면 합쳐라". 옮기는 동안에는 아직 옮기지 않은 화면이 쓰는 것을 세지 못해서 끈다
      'fsd/insignificant-slice': 'off',
    },
  },
]);

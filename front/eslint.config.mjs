import { defineConfig, globalIgnores } from 'eslint/config';
import nextVitals from 'eslint-config-next/core-web-vitals';
import nextTs from 'eslint-config-next/typescript';
import prettier from 'eslint-config-prettier/flat';

const eslintConfig = defineConfig([
  ...nextVitals,
  ...nextTs,
  // 저장소 최상위(lint-staged)에서 실행해도 Next.js 규칙이 front 폴더를 기준으로 동작하게 한다
  { settings: { next: { rootDir: import.meta.dirname } } },
  // TODO: 팀 코드 컨벤션의 "팀 규칙 1개"를 여기에 추가한다
  // Prettier와 겹치는 모양 규칙을 끈다 (항상 마지막에 둔다)
  prettier,
  globalIgnores(['.next/**', 'out/**', 'build/**', 'next-env.d.ts']),
]);

export default eslintConfig;

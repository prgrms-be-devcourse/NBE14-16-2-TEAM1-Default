/**
 * 커밋 직전, 스테이징된 프론트엔드 파일만 검사·정리한다 (팀 코드 컨벤션 > CI).
 * ESLint 경고가 하나라도 있으면 커밋이 실패한다.
 * 도구는 front/node_modules에 설치된 것을 쓰고, 설정 파일은 각 파일 위치에서 찾는다.
 */
const quote = (files) => files.map((file) => JSON.stringify(file)).join(' ');

export default {
  'front/**/*.{js,jsx,ts,tsx,mjs,cjs}': (files) => [
    `front/node_modules/.bin/eslint --fix --max-warnings=0 ${quote(files)}`,
    `front/node_modules/.bin/prettier --write ${quote(files)}`,
  ],
  'front/**/*.{json,css,md}': (files) => [
    `front/node_modules/.bin/prettier --write --ignore-unknown ${quote(files)}`,
  ],
};

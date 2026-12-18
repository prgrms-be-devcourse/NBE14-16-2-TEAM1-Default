/**
 * 팀 깃 컨벤션의 커밋 메시지 형식을 검사한다.
 *
 *   [이슈번호] type: 제목 (50자 이내)
 *
 *   본문 (무엇을, 왜)
 *
 *   Refs: HUB-TASK-12
 *
 * 예) [#12] feat: 링크 추가 API 구현
 */
const HEADER_PATTERN = /^\[#?(\d+)\] (\w+): (.+)$/;

const TYPES = ['feat', 'fix', 'refactor', 'style', 'docs', 'test', 'chore', 'build'];

export default {
  parserPreset: {
    parserOpts: {
      headerPattern: HEADER_PATTERN,
      headerCorrespondence: ['issue', 'type', 'subject'],
    },
  },
  plugins: [
    {
      rules: {
        'header-format': ({ header }) => [
          HEADER_PATTERN.test(header ?? ''),
          '커밋 메시지는 "[이슈번호] type: 제목" 형식이어야 합니다. 예) [#12] feat: 링크 추가 API 구현',
        ],
      },
    },
  ],
  rules: {
    'header-format': [2, 'always'],
    'type-enum': [2, 'always', TYPES],
    'type-case': [2, 'always', 'lower-case'],
    'subject-empty': [2, 'never'],
    'subject-max-length': [2, 'always', 50],
    'body-leading-blank': [2, 'always'],
    'footer-leading-blank': [2, 'always'],
  },
  helpUrl: '팀 노션 "깃 컨벤션 > 커밋 메시지 컨벤션"을 확인하세요.',
};

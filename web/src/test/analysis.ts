import type { Analysis, Decision, Proposal } from '../api/types'

/** 화면 확인과 테스트에만 쓰는 모의 AI 작업 기록. 실제 Claude 출력이 아니며 앱에는 포함되지 않는다. */
const pending: Decision = { status: 'pending', by: null, via: null, note: null, at: null }
const base = { interactionId: 'I1', createdAt: '2026-12-18T07:00:00Z', check: { status: 'valid', reasons: [] }, decision: pending, revises: null, supersededBy: null, runIds: [], input: null, explanation: null, fix: null }

export function mockAnalysis(runId: string, input: unknown): Analysis {
  const proposals: Proposal[] = [
    { ...base, id: 'P1', type: 'input', title: '[모의] 두 구독을 모두 가진 학생이 있는 공지', reason: '두 기능이 각자 발송하므로 겹치는 학생에게 두 번 갈 수 있습니다.', input, decision: { status: 'adopted', by: 'tester', via: 'web', note: null, at: null }, runIds: [runId] },
    { ...base, id: 'P2', type: 'input', title: '[모의] 구독자가 없는 공지', reason: '빈 목록에서 오류가 나는지 봅니다.', input: { domain: 'notice' }, check: { status: 'invalid', reasons: ['students가 없음'] } },
    {
      ...base,
      id: 'P3',
      type: 'explanation',
      title: '[모의] 두 발송 경로가 서로를 모릅니다',
      reason: null,
      explanation: {
        runId,
        rule: 'NOTICE_DUPLICATE',
        subjectId: 'S23',
        cause: '학과 발송과 키워드 발송이 각자 대상을 고르고, 이미 보낸 학생인지 확인하지 않습니다.',
        evidence: [{ kind: 'observation', version: 'MERGED', match: { studentId: 'S23' }, count: 2, verified: true }],
      },
    },
    {
      ...base,
      id: 'P4',
      type: 'fix',
      title: '[모의] 받을 학생을 한 번만 모으기',
      reason: '두 경로의 대상을 합친 뒤 학생마다 한 번 보냅니다.',
      fix: {
        runId,
        summary: '채널별 대상을 하나의 집합으로 합친 뒤 발송합니다.',
        files: ['NoticeService.java'],
        diff: '--- a/NoticeService.java\n+++ b/NoticeService.java\n@@ -10,3 +10,5 @@\n-for (var c : channels) c.recipients(notice).forEach(s -> sender.send(s, c));\n+var sent = new LinkedHashSet<String>();\n+for (var c : channels)\n+  c.recipients(notice).stream().filter(sent::add).forEach(s -> sender.send(s, c));\n',
        branch: null,
        commit: null,
        branchCreated: false,
      },
    },
  ]
  const ev = (version: string, quote: string) => [{ kind: 'code', version, path: 'NoticeService.java', line: 12, quote, verified: true }]
  return {
    id: 'AN-MOCK',
    status: 'done',
    error: null,
    projectId: 'notice-lab',
    domain: 'notice',
    refs: { a: 'feature/department', b: 'feature/keyword' },
    versions: {},
    engine: { tool: 'claude-code', model: null },
    createdAt: '2026-12-18T07:00:00Z',
    startedAt: '2026-12-18T07:00:05Z',
    finishedAt: '2026-12-18T07:01:05Z',
    durationMs: 60000,
    git: {
      merge: 'clean',
      conflictFiles: [],
      changes: [
        { side: 'A', branch: 'feature/department', files: [{ path: 'DepartmentChannel.java', added: 24, removed: 0 }] },
        { side: 'B', branch: 'feature/keyword', files: [{ path: 'KeywordChannel.java', added: 31, removed: 0 }] },
      ],
      sharedFiles: [],
    },
    ai: {
      summary: '[모의] 두 브랜치는 서로 다른 파일을 고쳤지만 둘 다 같은 발송 기록에 씁니다.',
      changes: [
        { side: 'A', summary: '[모의] 학과 구독자에게 공지를 보냅니다.', reads: [{ state: '학과 구독', evidence: ev('A', 'department.contains(s)') }], writes: [{ state: '발송 기록', evidence: ev('A', 'sender.send(s)') }] },
        { side: 'B', summary: '[모의] 키워드 구독자에게 공지를 보냅니다.', reads: [{ state: '키워드 구독', evidence: ev('B', 'keyword.contains(s)') }], writes: [{ state: '발송 기록', evidence: [] }] },
      ],
      interactions: [{ id: 'I1', state: '발송 기록', title: '[모의] 같은 학생에게 두 번 발송', reason: '두 구독을 모두 가진 학생은 양쪽 대상에 모두 들어갑니다.', evidence: ev('MERGED', 'channels.forEach(...)') }],
    },
    proposals,
  }
}

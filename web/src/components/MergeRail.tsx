import { useState } from 'react'
import type { RunDetail, VersionName } from '../api/types'
import { shortSha, type Tone } from '../model/labels'
import { cellState } from '../model/run'
import { refusedIn, versionOk, versionViolations } from '../model/story'
import { href } from '../router'
import { Badge, IdChips, StatusIcon } from './ui'

const ROLE: Record<VersionName, string> = { BASE: '갈라지기 전', A: '브랜치 A', B: '브랜치 B', MERGED: '합친 결과', FIXED: '고친 결과' }

/**
 * 두 브랜치가 갈라졌다 합쳐지는 그림. 회색 줄기에서 A(파랑, 원)와 B(보라, 네모)가 나오고
 * 합친 지점과 고친 지점에는 판정 표시를 둔다. 이름은 고리 바깥에, 결과는 줄 가까이에 적는다(B는 위아래가 반대). compact는 첫 화면용으로 글자를 줄인다.
 */
export function MergeRail({ run, compact }: { run: RunDetail; compact?: boolean }) {
  const [open, setOpen] = useState(false)
  const m = run.record?.merge
  const hasFixed = !!run.refs.fixed || !!run.versions.FIXED
  const broken = versionOk(run, 'MERGED') === false
  return (
    <div className="rail-wrap">
      <div className={`graph ${hasFixed ? 'has-fixed' : ''} ${compact ? 'graph-compact' : ''}`}>
        <Station run={run} v="BASE" compact={compact} />
        <svg className="graph-link" viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden>
          <path className="ln-a" d="M0 50 C55 50 45 25 100 25" />
          <path className="ln-b" d="M0 50 C55 50 45 75 100 75" />
        </svg>
        <div className="graph-pair">
          <Station run={run} v="A" compact={compact} />
          <Station run={run} v="B" compact={compact} />
        </div>
        <svg className={`graph-link ${m && !m.clean ? 'is-cut' : ''}`} viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden>
          <path className="ln-a" d="M0 25 C55 25 45 50 100 50" />
          <path className="ln-b" d="M0 75 C55 75 45 50 100 50" />
        </svg>
        <Station run={run} v="MERGED" emphasis={broken} compact={compact} />
        {hasFixed && (
          <>
            <span className="graph-dash" aria-hidden />
            <Station run={run} v="FIXED" compact={compact} />
          </>
        )}
      </div>
      {!compact && m && (
        <div className="rail-git">
          {m.clean ? <Badge tone="ok">Git 자동 병합 성공 · 충돌 파일 0개</Badge> : <Badge tone="warn">Git 텍스트 충돌 · {m.conflictFiles.length}개 파일</Badge>}
          {!m.clean && <IdChips ids={m.conflictFiles} tone="warn" />}
          <button className="link" onClick={() => setOpen((o) => !o)} aria-expanded={open}>
            {open ? 'Git 출력 접기' : 'Git 출력 보기'}
          </button>
          {open && <pre className="pre">{m.gitOutput}</pre>}
        </div>
      )}
    </div>
  )
}

function Station({ run, v, emphasis, compact }: { run: RunDetail; v: VersionName; emphasis?: boolean; compact?: boolean }) {
  const c = cellState(run, v)
  const ok = versionOk(run, v)
  const n = versionViolations(run, v)
  const t = 'exec' in c ? c.exec.teamTests : undefined
  const branch = v === 'A' ? run.refs.a : v === 'B' ? run.refs.b : v === 'FIXED' ? run.refs.fixed : null
  const refused = refusedIn(run, v)
  const waiting = c.kind === 'running' || c.kind === 'queued'
  const tone: Tone = c.kind !== 'executed' ? c.tone : ok === null ? 'muted' : ok && n === 0 ? (refused ? 'warn' : 'ok') : 'bad'
  const rule =
    c.kind !== 'executed' ? (
      // 그림의 마디는 좁아서 "관측 완료 · 판정 대기"가 잘린다. 앞부분만 쓰고 전체는 아래 표가 보여 준다
      <Badge tone={c.tone} title={c.label}>{c.label.split(' · ')[0]}</Badge>
    ) : ok === null ? (
      <Badge tone="muted">기록 없음</Badge>
    ) : ok && n === 0 && refused ? (
      <Badge tone="warn">요청 거절됨</Badge>
    ) : ok && n === 0 ? (
      <Badge tone="ok">규칙 지킴</Badge>
    ) : (
      <Badge tone="bad">위반 {n || '있음'}</Badge>
    )
  const lane = compact && (v === 'A' || v === 'B')
  const body = (
    <>
      <span className="stn-id">
        {!lane && <span className="stn-name">{ROLE[v]}</span>}
        {branch && (!compact || lane) && (
          <span className="stn-ref" title={branch}>
            {branch}
          </span>
        )}
        {!compact && (
          <span className="stn-sha" title={run.versions[v] ?? undefined}>
            {shortSha(run.versions[v])}
          </span>
        )}
      </span>
      <span className="stn-line">
        {v === 'BASE' && <i className="joint joint-r" aria-hidden />}
        {v === 'MERGED' && <i className="joint joint-l" aria-hidden />}
        {v === 'MERGED' || v === 'FIXED' ? <span className="mk mk-verdict">{waiting ? <span className="spinner" aria-hidden /> : <StatusIcon tone={tone} />}</span> : <span className="mk" />}
      </span>
      <span className="stn-facts">
        {!compact && c.kind === 'executed' && (
          <span>
            팀 테스트{' '}
            {!t || t.status === 'NOT_RUN' ? (
              <Badge tone="muted">실행 안 됨</Badge>
            ) : (
              <Badge tone={t.status === 'PASSED' ? 'ok' : 'bad'}>
                {t.status === 'PASSED' ? '통과' : '실패'} {t.tests != null ? `${t.tests - (t.failed ?? 0)}/${t.tests}` : ''}
              </Badge>
            )}
          </span>
        )}
        {rule}
      </span>
    </>
  )
  const cls = `rail-node node-${v} ${emphasis ? 'is-broken' : ''}`
  // 첫 화면에서는 카드 전체가 링크라 지점마다 링크를 두지 않는다
  return compact ? (
    <span className={cls}>{body}</span>
  ) : (
    <a className={cls} href={href(`/runs/${run.runId}/detail?v=${v}`)}>
      {body}
    </a>
  )
}

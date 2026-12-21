import { useEffect, useId, useState, type KeyboardEvent } from 'react'

/**
 * 이름을 치면 걸러지는 브랜치 선택 칸. 브랜치가 많은 저장소에서도 찾을 수 있게 한다.
 * 반대쪽에서 이미 고른 브랜치(taken)는 보이되 고를 수 없다.
 */
export function BranchPicker({
  id,
  value,
  onChange,
  branches,
  optional,
  taken,
  takenNote,
  invalid,
}: {
  id: string
  value: string
  onChange: (v: string) => void
  branches: string[]
  optional?: boolean
  taken?: string[]
  takenNote?: string
  invalid?: boolean
}) {
  const listId = useId()
  const [open, setOpen] = useState(false)
  // null이면 글자를 치는 중이 아니라서 고른 값을 그대로 보여 준다
  const [query, setQuery] = useState<string | null>(null)
  const [active, setActive] = useState(0)
  const q = (query ?? '').trim().toLowerCase()
  const options = q ? branches.filter((b) => b.toLowerCase().includes(q)) : [...(optional ? [''] : []), ...branches]
  const blocked = (b: string) => !!b && !!taken?.includes(b)

  useEffect(() => {
    if (open) document.getElementById(`${listId}-${active}`)?.scrollIntoView?.({ block: 'nearest' })
  }, [open, active, listId])

  const show = () => {
    setOpen(true)
    setActive(Math.max(0, options.indexOf(value)))
  }
  const close = () => {
    setQuery(null)
    setOpen(false)
  }
  const pick = (b: string) => {
    if (blocked(b)) return
    onChange(b)
    close()
  }
  const move = (step: 1 | -1) => {
    if (!options.length) return
    let i = active
    for (let n = 0; n < options.length; n++) {
      i = (i + step + options.length) % options.length
      if (!blocked(options[i])) break
    }
    setActive(i)
  }
  const onKey = (e: KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault()
      if (open) move(e.key === 'ArrowDown' ? 1 : -1)
      else show()
    } else if (e.key === 'Enter' && open) {
      e.preventDefault()
      if (options[active] !== undefined) pick(options[active])
    } else if (e.key === 'Escape' && open) {
      e.preventDefault()
      close()
    }
  }

  return (
    <div
      className="combo"
      onBlur={(e) => {
        if (!e.currentTarget.contains(e.relatedTarget)) close()
      }}
    >
      <input
        id={id}
        role="combobox"
        aria-expanded={open}
        aria-controls={listId}
        aria-autocomplete="list"
        aria-activedescendant={open && options[active] !== undefined ? `${listId}-${active}` : undefined}
        aria-invalid={invalid || undefined}
        autoComplete="off"
        spellCheck={false}
        placeholder={optional ? '없음' : '브랜치 이름으로 찾기'}
        value={query ?? value}
        onFocus={(e) => e.target.select()}
        onClick={show}
        onChange={(e) => {
          setQuery(e.target.value)
          setOpen(true)
          setActive(0)
        }}
        onKeyDown={onKey}
      />
      {open && (
        <ul className="combo-list" id={listId} role="listbox">
          {options.length === 0 && (
            <li className="combo-empty" role="presentation">
              이름에 "{query}"가 들어간 브랜치가 없습니다
            </li>
          )}
          {options.map((b, i) => (
            <li
              key={b || '(none)'}
              id={`${listId}-${i}`}
              role="option"
              aria-selected={b === value}
              aria-disabled={blocked(b) || undefined}
              className={i === active ? 'is-active' : ''}
              onMouseDown={(e) => e.preventDefault()}
              onMouseEnter={() => setActive(i)}
              onClick={() => pick(b)}
            >
              <span>{b || '없음'}</span>
              {blocked(b) ? <span className="combo-note">{takenNote}</span> : b === value && b ? <span className="combo-note">선택됨</span> : null}
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

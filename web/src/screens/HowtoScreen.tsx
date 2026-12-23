import { Fragment } from 'react'
import { HOWTO, HOWTO_ITEMS, howtoVideo } from '../guides/howto'
import { useApi } from '../hooks'
import { useLang, useT } from '../i18n'
import { href } from '../router'

/** `명령`으로 적은 곳을 코드 모양으로 보여 준다 */
function Step({ text }: { text: string }) {
  return <li>{text.split('`').map((part, n) => (n % 2 ? <code key={n}>{part}</code> : <Fragment key={n}>{part}</Fragment>))}</li>
}

/** #/howto, #/howto/<id>: 할 일을 고르면 그 부분의 짧은 영상과 순서만 보여 준다 */
export function HowtoScreen({ id }: { id?: string }) {
  const t = useT()
  const { lang } = useLang()
  const installed = useApi().mode === 'http'
  const n = HOWTO_ITEMS.findIndex((x) => x.id === id)
  const item = n < 0 ? undefined : HOWTO_ITEMS[n]
  const near = (k: number, label: string) => {
    const x = HOWTO_ITEMS[k]
    return x && n >= 0 ? (
      <a className="btn" href={href(`/howto/${x.id}`)}>
        {label}: {x.title[lang]}
      </a>
    ) : null
  }
  return (
    <div className="page">
      <h1>{t('영상으로 보는 사용법', 'How-to videos')}</h1>
      <p className="block-detail">
        {t('하려는 일을 고르면 그 부분만 짧은 영상으로 보여 줍니다.', 'Pick what you want to do and watch only that part as a short video.')}{' '}
        {installed && t('영상은 이 PC에 함께 설치된 파일이라 인터넷 없이 나옵니다.', 'The videos are installed with the app, so they play without the internet.')}{' '}
        {t(
          '0.12.0 화면을 찍은 것이라 지금 화면과 문구가 조금 다를 수 있고, 소리는 없습니다.',
          'They were recorded on 0.12.0, so wording may differ slightly from the current screens. They have no sound, and the captions in them are in Korean.',
        )}{' '}
        {installed && <a href={href('/help')}>{t('글로 된 도움말 보기', 'Read the written Help')}</a>}
      </p>
      <div className="howto">
        <nav className="howto-list" aria-label={t('사용법 목록', 'How-to list')}>
          {HOWTO.map((g) => (
            <section key={g.title.ko}>
              <h2>{g.title[lang]}</h2>
              <ul>
                {g.items.map((x) => (
                  <li key={x.id}>
                    <a href={href(`/howto/${x.id}`)} aria-current={x.id === item?.id ? 'page' : undefined}>
                      <span>{x.title[lang]}</span>
                      <span className="howto-len">{t(`${x.seconds}초`, `${x.seconds}s`)}</span>
                    </a>
                  </li>
                ))}
              </ul>
            </section>
          ))}
        </nav>
        <section className="block howto-view" aria-live="polite">
          {item ? (
            <>
              {/* key: 항목을 바꾸면 영상을 처음부터 다시 불러온다 */}
              <video key={item.id} src={howtoVideo(item.id)} controls muted playsInline preload="metadata" aria-label={item.title[lang]} />
              <h2>{item.title[lang]}</h2>
              <ol>
                {item.steps.map((s) => (
                  <Step key={s.ko} text={s[lang]} />
                ))}
              </ol>
              <p className="howto-near">
                {near(n - 1, t('이전', 'Previous'))}
                {near(n + 1, t('다음', 'Next'))}
              </p>
            </>
          ) : (
            <p className="block-detail">
              {id
                ? t('없는 사용법입니다. 목록에서 골라 주세요.', 'There is no such how-to. Pick one from the list.')
                : t('목록에서 하려는 일을 골라 주세요.', 'Pick what you want to do from the list.')}
            </p>
          )}
        </section>
      </div>
    </div>
  )
}

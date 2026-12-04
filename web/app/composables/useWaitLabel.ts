// "90" -> "2 min", "30" -> "30 s": para los bloqueos por rate limit, que duran minutos.
export function useWaitLabel() {
  const { t } = useI18n()
  return (seconds: number) => seconds >= 60
    ? t('auth.wait.min', { n: Math.ceil(seconds / 60) })
    : t('auth.wait.sec', { n: seconds })
}

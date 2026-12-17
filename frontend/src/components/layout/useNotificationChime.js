import { useEffect, useRef } from 'react'

// Reuse one audio context while the header is mounted. Browsers generally
// require the first resume to happen inside a user gesture.
export function useNotificationChime(account, unread) {
  const audio = useRef(null)
  const previous = useRef(null)

  useEffect(() => {
    if (!window.AudioContext) return
    const unlock = () => {
      try {
        const ctx = audio.current ??= new window.AudioContext()
        if (ctx.state === 'suspended') void ctx.resume().catch(() => {})
      } catch { /* Audio is optional on restricted devices. */ }
    }
    window.addEventListener('click', unlock, true)
    window.addEventListener('keydown', unlock, true)
    return () => {
      window.removeEventListener('click', unlock, true)
      window.removeEventListener('keydown', unlock, true)
      void audio.current?.close().catch(() => {})
      audio.current = null
    }
  }, [])

  useEffect(() => {
    const last = previous.current
    previous.current = { account, unread }
    // Baseline the first successful poll; never ring for old unread messages.
    if (!account || last?.account !== account || !(unread > last.unread)) return
    const ctx = audio.current
    if (ctx?.state !== 'running') return
    const now = ctx.currentTime
    for (const frequency of [880, 1320]) {
      const tone = ctx.createOscillator()
      const volume = ctx.createGain()
      tone.frequency.value = frequency
      volume.gain.setValueAtTime(0, now)
      volume.gain.linearRampToValueAtTime(frequency === 880 ? 0.055 : 0.025, now + 0.012)
      volume.gain.exponentialRampToValueAtTime(0.0001, now + 0.42)
      tone.connect(volume).connect(ctx.destination)
      tone.start(now)
      tone.stop(now + 0.43)
    }
  }, [account, unread])
}

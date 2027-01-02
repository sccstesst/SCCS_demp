import { useEffect, useRef, useState } from 'react'
import jsQR from 'jsqr'

export default function QrScanner({ onScan }) {
  const video = useRef(null), stream = useRef(null), frame = useRef(0), generation = useRef(0)
  const [camera, setCamera] = useState('off')
  const [error, setError] = useState('')

  function release() {
    generation.current += 1
    cancelAnimationFrame(frame.current)
    stream.current?.getTracks().forEach(track => track.stop())
    stream.current = null
    if (video.current) video.current.srcObject = null
  }
  function stop() { release(); setCamera('off') }
  useEffect(() => () => release(), [])

  async function start() {
    setError(''); setCamera('starting')
    const current = ++generation.current
    try {
      if (!navigator.mediaDevices?.getUserMedia) throw new Error('Camera cần HTTPS hoặc localhost. Bạn có thể chọn ảnh QR.')
      const media = await navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: 'environment' } }, audio: false })
      if (current !== generation.current) { media.getTracks().forEach(track => track.stop()); return }
      stream.current = media
      video.current.srcObject = media
      await video.current.play()
      if (current !== generation.current) return
      setCamera('on')
      const canvas = document.createElement('canvas'), ctx = canvas.getContext('2d', { willReadFrequently: true })
      let last = 0
      function scan(time) {
        if (current !== generation.current) return
        const v = video.current
        if (v?.readyState >= 2 && v.videoWidth && time - last >= 200) {
          last = time
          const scale = Math.min(1, 960 / Math.max(v.videoWidth, v.videoHeight))
          const width = Math.round(v.videoWidth * scale), height = Math.round(v.videoHeight * scale)
          if (canvas.width !== width || canvas.height !== height) { canvas.width = width; canvas.height = height }
          ctx.drawImage(v, 0, 0, width, height)
          const pixels = ctx.getImageData(0, 0, width, height)
          const result = jsQR(pixels.data, width, height, { inversionAttempts: 'dontInvert' })
          if (result) { stop(); onScan(result.data); return }
        }
        frame.current = requestAnimationFrame(scan)
      }
      frame.current = requestAnimationFrame(scan)
    } catch (err) {
      if (current !== generation.current) return
      stop(); setError(err.name === 'NotAllowedError' ? 'Bạn chưa cấp quyền camera. Hãy chọn ảnh QR hoặc cấp quyền trong trình duyệt.' : err.message)
    }
  }

  async function readImage(file) {
    if (!file) return
    stop(); setError('')
    const current = generation.current
    let bitmap
    try {
      bitmap = await createImageBitmap(file)
      if (current !== generation.current) return
      const scale = Math.min(1, 1600 / Math.max(bitmap.width, bitmap.height))
      const canvas = document.createElement('canvas')
      canvas.width = Math.max(1, Math.round(bitmap.width * scale)); canvas.height = Math.max(1, Math.round(bitmap.height * scale))
      const ctx = canvas.getContext('2d', { willReadFrequently: true })
      ctx.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
      const pixels = ctx.getImageData(0, 0, canvas.width, canvas.height)
      const result = jsQR(pixels.data, pixels.width, pixels.height)
      if (!result) throw new Error('Không tìm thấy QR trong ảnh.')
      onScan(result.data)
    } catch (err) { if (current === generation.current) setError(err.message || 'Không đọc được ảnh.') }
    finally { bitmap?.close() }
  }

  return <div className="qr-scanner">
    <div className="qr-preview" hidden={camera !== 'on'}><video ref={video} muted playsInline /></div>
    <div className="qr-actions"><button type="button" onClick={camera === 'on' ? stop : start} disabled={camera === 'starting'}>
      {camera === 'on' ? 'Dừng camera' : camera === 'starting' ? 'Đang mở camera…' : 'Mở camera quét QR'}</button>
      <label className="qr-upload">Chọn ảnh QR<input type="file" accept="image/*" onChange={e => { readImage(e.target.files?.[0]); e.target.value = '' }} /></label></div>
    {error && <p className="qr-error" role="alert">{error}</p>}
  </div>
}

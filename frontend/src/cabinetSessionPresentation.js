export function sessionPresentation(state, completed = false) {
  if (completed) return { label: 'Đã kết thúc phiên', step: 3, tone: 'complete' }
  if (state === 'OPEN_PENDING') return { label: 'Đang chờ mở tủ', step: 1, tone: 'pending' }
  if (state === 'ACTIVE') return { label: 'Phiên mua đang diễn ra', step: 2, tone: 'active' }
  if (state) return { label: 'Trạng thái phiên chưa xác định', step: 0, tone: 'pending' }
  return { label: 'Chưa bắt đầu phiên', step: 0, tone: 'idle' }
}

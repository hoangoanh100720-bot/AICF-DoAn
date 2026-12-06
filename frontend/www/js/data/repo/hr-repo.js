/** REPOSITORY KHỐI 10 - CHẤM CÔNG & NHÂN SỰ (TV4). */
import { api } from '../api.js';

export const attendanceRepo = {
  today: () => api.get('/api/attendance/today'),             // { state, record, schedule }
  checkIn: () => api.post('/api/attendance/check-in'),
  toggleBreak: () => api.post('/api/attendance/break'),
  checkOut: () => api.post('/api/attendance/check-out'),
  month: (month, userId) => api.get('/api/attendance/month', { month, userId }),  // bảng công + lương
  rates: () => api.get('/api/attendance/rates'),             // quyền HR_MANAGE
  updateRates: (rates) => api.put('/api/attendance/rates', { rates }),
};

export const hrRepo = {
  schedule: (from, to) => api.get('/api/hr/schedule', { from, to }),
  saveSchedule: (data) => api.put('/api/hr/schedule', data), // { userId, workDate, startTime, endTime, note }
  deleteSchedule: (id) => api.delete(`/api/hr/schedule/${id}`),
  copyWeek: (fromDate) => api.post('/api/hr/schedule/copy-week', { fromDate }),
  myRequests: () => api.get('/api/hr/requests/mine'),
  createRequest: (data) => api.post('/api/hr/requests', data), // { type: LEAVE|ADVANCE, fromDate, toDate, amount, reason }
  cancelRequest: (id) => api.post(`/api/hr/requests/${id}/cancel`),
  inbox: (status = 'PENDING') => api.get('/api/hr/requests', { status }),
  decide: (id, approve, note) => api.post(`/api/hr/requests/${id}/decide`, { approve, note }),
};

import apiClient from './apiClient'

// Admin console API. User/violation/payment/certificate read-models live under
// /api/admin; exam and question management use the dedicated /api/exams and
// /api/questions controllers.
export const adminAPI = {
	// ----- Admin read models (/api/admin) -----
	getAllUsers: (params) => apiClient.get('/admin/users', { params }),

	getUserById: (userId) => apiClient.get(`/admin/users/${userId}`),

	setUserEnabled: (userId, enabled) =>
		apiClient.patch(`/admin/users/${userId}/${enabled ? 'enable' : 'disable'}`, {}),

	setUserLocked: (userId, locked) =>
		apiClient.patch(`/admin/users/${userId}/${locked ? 'lock' : 'unlock'}`, {}),

	getAdminQuestions: (params) => apiClient.get('/admin/questions', { params }),

	// Optional filters: search, status, paymentMethod, gatewayMode, from, to (ISO
	// instants; `to` is exclusive). The report download takes the same filters.
	getAdminPayments: (params) => apiClient.get('/admin/payments', { params }),

	// The payment report as a file. Pass the list filters plus `format`
	// (EXCEL | CSV) and the browser's `timeZone`, which the file's timestamps use.
	exportAdminPayments: (params) =>
		apiClient.get('/admin/payments/export', { params, responseType: 'blob', timeout: 120000 }),

	// Asks Razorpay what became of a payment. A pending or failed payment it
	// confirms as captured becomes SUCCESS, and the payment mode is filled in;
	// nothing is ever downgraded. The response message says what was found.
	reconcilePayment: (transactionId) =>
		apiClient.post(`/admin/payments/${encodeURIComponent(transactionId)}/reconcile`, {}),

	downloadPaymentReceipt: (transactionId) =>
		apiClient.get(`/admin/payments/${encodeURIComponent(transactionId)}/receipt`, { responseType: 'blob' }),

	getCertificationApplications: (params) =>
		apiClient.get('/admin/certification-applications', { params }),

	getAdminCertifications: (params) => apiClient.get('/admin/certifications', { params }),

	getAdminCertificates: (params) => apiClient.get('/admin/certificates', { params }),

	getAllViolations: (params) => apiClient.get('/admin/violations', { params }),

	getSessionViolations: (sessionId) => apiClient.get(`/admin/sessions/${sessionId}/violations`),

	getAllRecordings: (params) => apiClient.get('/admin/recordings', { params }),

	getSessionRecordings: (sessionId) => apiClient.get(`/admin/sessions/${sessionId}/recordings`),

	// Who did what, to whom, and whether it succeeded — logins, password
	// resets, admin actions on users/payments/certificates, exam lifecycle.
	getAuditLogs: (params) => apiClient.get('/admin/audit-logs', { params }),

	// ----- Exam tracker (/api/admin/exam-tracker) -----
	// Every paid or booked application with the stage it has reached (UPCOMING,
	// LIVE, AWAITING_SLOT, MISSED, COMPLETED, TERMINATED, CLOSED). Unfiltered;
	// the console groups and searches it.
	getExamTracker: () => apiClient.get('/admin/exam-tracker'),

	// One application end to end: payment, slot, session, every question its
	// attempt drew with the candidate's answer and verdict, violations, certificate.
	getExamTrackerBooking: (applicationId) => apiClient.get(`/admin/exam-tracker/${applicationId}`),

	// ----- Board analytics (/api/admin/analytics) -----
	// All-time totals plus `months` (1–36) of monthly trends. Pass the browser's
	// `timeZone` so a payment or sign-up lands in the month the admin reads it in.
	getAnalytics: (params) => apiClient.get('/admin/analytics', { params }),

	// ----- Testimonials (/api/admin/testimonials) -----
	// `status` (PENDING | APPROVED | REJECTED) is optional; omitted lists all.
	getTestimonials: (params) => apiClient.get('/admin/testimonials', { params }),

	// { status: 'APPROVED' | 'REJECTED', reviewNote? }. The note is shown to the candidate.
	reviewTestimonial: (testimonialId, data) =>
		apiClient.patch(`/admin/testimonials/${testimonialId}/status`, data),

	// { editedQuote } fixes typos; the candidate's original is kept. Blank restores it.
	editTestimonialQuote: (testimonialId, editedQuote) =>
		apiClient.patch(`/admin/testimonials/${testimonialId}/quote`, { editedQuote }),

	// ----- Proctoring rules (/api/admin/proctoring-policies) -----
	// The default rules apply to every exam without rules of its own. A save
	// sends back the `version` it loaded; a 409 means another admin saved first.
	getDefaultProctoringPolicy: () => apiClient.get('/admin/proctoring-policies/default'),

	updateDefaultProctoringPolicy: (data) => apiClient.put('/admin/proctoring-policies/default', data),

	// Every exam, flagged with whether it has rules of its own.
	getExamProctoringPolicies: () => apiClient.get('/admin/proctoring-policies/exams'),

	getExamProctoringPolicy: (examId) => apiClient.get(`/admin/proctoring-policies/exams/${examId}`),

	updateExamProctoringPolicy: (examId, data) =>
		apiClient.put(`/admin/proctoring-policies/exams/${examId}`, data),

	// Deletes the exam's own rules, so it follows the default again.
	resetExamProctoringPolicy: (examId) => apiClient.delete(`/admin/proctoring-policies/exams/${examId}`),

	// ----- Exam attempts (/api/admin/attempt-policies) -----
	// How many attempts one payment covers, per certification level. A save
	// sends back the `version` it loaded; a 409 means another admin saved first.
	getAttemptPolicies: () => apiClient.get('/admin/attempt-policies'),

	updateAttemptPolicy: (level, data) => apiClient.put(`/admin/attempt-policies/${level}`, data),

	// ----- Exam fees (/api/admin/fee-policies) -----
	// The regular fee and any offer price, per certification level. A save sends
	// back the `version` it loaded; a 409 means another admin saved first.
	getFeePolicies: () => apiClient.get('/admin/fee-policies'),

	updateFeePolicy: (level, data) => apiClient.put(`/admin/fee-policies/${level}`, data),

	// ----- Exam management (/api/exams) -----
	getAllExams: (params) => apiClient.get('/exams', { params }),

	createExam: (data) => apiClient.post('/exams', data),

	updateExam: (examId, data) => apiClient.put(`/exams/${examId}`, data),

	publishExam: (examId) => apiClient.post(`/exams/${examId}/publish`, {}),

	scheduleExam: (examId, data) => apiClient.post(`/exams/${examId}/schedule`, data),

	// Every exam's booking window plus how many paid candidates are waiting on
	// it. Separate from getAllExams because the counts are an aggregate over
	// every application, which the exam list has no use for.
	getBookingWindows: () => apiClient.get('/exams/booking-windows'),

	// ----- Question management (/api/questions) -----
	getAllQuestions: (params) => apiClient.get('/questions', { params }),

	createQuestion: (data) => apiClient.post('/questions', data),

	updateQuestion: (questionId, data) => apiClient.put(`/questions/${questionId}`, data),

	deleteQuestion: (questionId) => apiClient.delete(`/questions/${questionId}`),

	bulkDeleteQuestions: (questionIds) => apiClient.post('/questions/bulk-delete', { questionIds }),

	bulkUploadQuestions: (file) => {
		const formData = new FormData()
		formData.append('file', file)
		return apiClient.post('/questions/bulk-upload', formData, {
			headers: { 'Content-Type': 'multipart/form-data' },
			// Every row is validated and saved server-side; a sheet of a few hundred
			// questions can outlast the default 20s timeout.
			timeout: 120000,
		})
	},
}

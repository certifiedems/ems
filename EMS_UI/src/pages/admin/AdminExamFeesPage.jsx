// ems_frontend/src/pages/admin/AdminExamFeesPage.jsx
import { useCallback, useEffect, useState } from 'react'
import {
  Alert, Box, Button, FormControlLabel, Grid, InputAdornment, Paper, Skeleton, Snackbar, Stack, Switch,
  TextField, Typography
} from '@mui/material'
import SaveIcon from '@mui/icons-material/SaveRounded'
import UndoIcon from '@mui/icons-material/UndoRounded'
import { adminAPI } from '../../api/adminAPI'
import PageHeader from '../../components/common/PageHeader'
import PcbDateField from '../../components/common/PcbDateField'
import { fonts, tone } from '../../styles/tokens'

/** The same bounds ExamFeePolicyRequest validates on the server. */
const FEE_LIMITS = { min: 1, max: 1000000 }
const LABEL_MAX = 80

const rupees = (value) =>
  `₹${Number(value).toLocaleString('en-IN', { minimumFractionDigits: 0, maximumFractionDigits: 2 })}`

const errorMessage = (err, fallback) => {
  const data = err.response?.data
  if (data?.message === 'Validation failed' && data.errors?.length) {
    return data.errors.join(' · ')
  }
  return data?.message || fallback
}

/**
 * An ISO instant as the local `YYYY-MM-DDTHH:mm` text `PcbDateField` works in.
 * Handing it UTC would shift an offer's end by the admin's offset — for India,
 * five and a half hours of the wrong price.
 */
const toLocalInputValue = (isoString) => {
  if (!isoString) return ''
  const date = new Date(isoString)
  if (Number.isNaN(date.getTime())) return ''
  return new Date(date.getTime() - date.getTimezoneOffset() * 60 * 1000).toISOString().slice(0, 16)
}

/** A local `YYYY-MM-DDTHH:mm` back to the ISO instant the API takes. */
const toIso = (localValue) => {
  if (!localValue) return null
  const date = new Date(localValue)
  return Number.isNaN(date.getTime()) ? null : date.toISOString()
}

const formatWhen = (isoString) =>
  new Date(isoString).toLocaleString(undefined, {
    day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit'
  })

const lastSavedLine = (policy) => {
  if (!policy.updatedAt) return 'Built-in fee — nothing saved yet'
  const when = new Date(policy.updatedAt).toLocaleString()
  return policy.updatedBy ? `Last saved by ${policy.updatedBy} · ${when}` : `Last saved ${when}`
}

const toDraft = (policy) => ({
  baseFee: String(Number(policy.baseFee)),
  offerOn: policy.offerFee != null,
  offerFee: policy.offerFee != null ? String(Number(policy.offerFee)) : '',
  offerLabel: policy.offerLabel || '',
  offerStartsAt: toLocalInputValue(policy.offerStartsAt),
  offerEndsAt: toLocalInputValue(policy.offerEndsAt)
})

const sameDraft = (a, b) => JSON.stringify(a) === JSON.stringify(b)

/** A whole number of rupees or rupees and paise, inside the server's bounds. */
const amountError = (raw) => {
  if (raw === '') return 'Required'
  const value = Number(raw)
  if (!Number.isFinite(value) || !/^\d+(\.\d{1,2})?$/.test(String(raw).trim())) {
    return 'Enter an amount like 999 or 999.50'
  }
  if (value < FEE_LIMITS.min || value > FEE_LIMITS.max) {
    return `From ${rupees(FEE_LIMITS.min)} to ${rupees(FEE_LIMITS.max)}`
  }
  return ''
}

/** The cross-field rules the server applies, checked here so Save is never a surprise. */
const validate = (draft) => {
  const errors = { baseFee: amountError(draft.baseFee) }
  if (draft.offerOn) {
    errors.offerFee = amountError(draft.offerFee)
    if (!errors.offerFee && !errors.baseFee && Number(draft.offerFee) >= Number(draft.baseFee)) {
      errors.offerFee = 'Must be lower than the regular fee'
    }
    if (draft.offerLabel.length > LABEL_MAX) {
      errors.offerLabel = `At most ${LABEL_MAX} characters`
    }
    const start = toIso(draft.offerStartsAt)
    const end = toIso(draft.offerEndsAt)
    if (start && end && new Date(end) <= new Date(start)) {
      errors.offerEndsAt = 'Must be after the start'
    } else if (end && new Date(end) <= new Date()) {
      errors.offerEndsAt = 'Already in the past'
    }
  }
  return Object.fromEntries(Object.entries(errors).filter(([, message]) => message))
}

const STATUS = {
  NONE: { label: 'No offer', t: tone.neutral },
  SCHEDULED: { label: 'Offer scheduled', t: tone.info },
  ACTIVE: { label: 'Offer live', t: tone.green },
  EXPIRED: { label: 'Offer ended', t: tone.danger }
}

const StatusPill = ({ status }) => {
  const { label, t } = STATUS[status] || STATUS.NONE
  return (
    <Box
      component="span"
      sx={{
        px: 1,
        py: 0.25,
        borderRadius: '999px',
        fontSize: 11,
        fontWeight: 700,
        letterSpacing: '.3px',
        color: t.fg,
        background: t.bg,
        border: `1px solid ${t.border}`,
        whiteSpace: 'nowrap'
      }}
    >
      {label}
    </Box>
  )
}

/** What the saved settings mean for a candidate paying right now. */
const CurrentFeeLine = ({ policy }) => {
  const discounted = policy.offerStatus === 'ACTIVE'
  return (
    <Stack direction="row" spacing={1} alignItems="baseline" flexWrap="wrap">
      <Typography variant="body2" color="text.secondary">Candidates pay now</Typography>
      <Typography sx={{ fontFamily: fonts.mono, fontWeight: 700 }}>{rupees(policy.currentFee)}</Typography>
      {discounted && (
        <Typography variant="body2" color="text.secondary" sx={{ textDecoration: 'line-through' }}>
          {rupees(policy.baseFee)}
        </Typography>
      )}
    </Stack>
  )
}

const discountLine = (draft, errors) => {
  if (!draft.offerOn || errors.baseFee || errors.offerFee) return null
  const base = Number(draft.baseFee)
  const offer = Number(draft.offerFee)
  const percent = Math.round(((base - offer) / base) * 100)
  return `${percent}% off · candidates save ${rupees(base - offer)}`
}

const windowLine = (draft) => {
  const start = toIso(draft.offerStartsAt)
  const end = toIso(draft.offerEndsAt)
  if (!start && !end) return 'Runs from the moment you save until you turn it off.'
  if (!start) return `Runs from the moment you save until ${formatWhen(end)}.`
  if (!end) return `Runs from ${formatWhen(start)} until you turn it off.`
  return `Runs from ${formatWhen(start)} until ${formatWhen(end)}.`
}

const LevelCard = ({ policy, draft, onChange, onDiscard, onSave, saving }) => {
  const errors = validate(draft)
  const dirty = !sameDraft(draft, toDraft(policy))
  const t = tone.copper
  const set = (field) => (value) => onChange({ ...draft, [field]: value })

  return (
    <Paper sx={{ p: 2.5, height: '100%', display: 'flex', flexDirection: 'column', gap: 2 }}>
      <Stack direction="row" spacing={1.5} alignItems="center">
        <Box
          sx={{
            flex: 'none',
            width: 42,
            height: 42,
            borderRadius: '12px',
            display: 'grid',
            placeItems: 'center',
            fontFamily: fonts.mono,
            fontWeight: 700,
            color: t.fg,
            background: t.bg,
            border: `1.5px solid ${t.border}`
          }}
        >
          {policy.certificationLevel}
        </Box>
        <Box sx={{ minWidth: 0, flex: 1 }}>
          <Stack direction="row" spacing={1} alignItems="center" justifyContent="space-between">
            <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
              {policy.certificationLevel} exam
            </Typography>
            <StatusPill status={policy.offerStatus} />
          </Stack>
          <Typography variant="caption" color="text.secondary" sx={{ display: 'block' }}>
            {lastSavedLine(policy)}
          </Typography>
        </Box>
      </Stack>

      <CurrentFeeLine policy={policy} />

      <TextField
        fullWidth
        label="Regular fee"
        value={draft.baseFee}
        onChange={(e) => set('baseFee')(e.target.value)}
        inputProps={{ inputMode: 'decimal' }}
        InputProps={{ startAdornment: <InputAdornment position="start">₹</InputAdornment> }}
        error={Boolean(errors.baseFee)}
        helperText={errors.baseFee || 'Charged whenever no offer is running'}
        disabled={saving}
      />

      <FormControlLabel
        control={
          <Switch
            checked={draft.offerOn}
            onChange={(e) => set('offerOn')(e.target.checked)}
            disabled={saving}
          />
        }
        label="Run an offer"
      />

      {draft.offerOn && (
        <Stack spacing={2}>
          <TextField
            fullWidth
            label="Offer price"
            value={draft.offerFee}
            onChange={(e) => set('offerFee')(e.target.value)}
            inputProps={{ inputMode: 'decimal' }}
            InputProps={{ startAdornment: <InputAdornment position="start">₹</InputAdornment> }}
            error={Boolean(errors.offerFee)}
            helperText={errors.offerFee || discountLine(draft, errors) || ' '}
            disabled={saving}
          />
          <TextField
            fullWidth
            label="Offer name (optional)"
            placeholder="e.g. Diwali offer"
            value={draft.offerLabel}
            onChange={(e) => set('offerLabel')(e.target.value)}
            inputProps={{ maxLength: LABEL_MAX }}
            error={Boolean(errors.offerLabel)}
            helperText={errors.offerLabel || 'Shown to candidates on the payment page'}
            disabled={saving}
          />
          <PcbDateField
            type="datetime-local"
            fullWidth
            label="Starts (optional)"
            value={draft.offerStartsAt}
            onChange={set('offerStartsAt')}
            disabled={saving}
          />
          <PcbDateField
            type="datetime-local"
            fullWidth
            label="Ends (optional)"
            value={draft.offerEndsAt}
            min={draft.offerStartsAt || undefined}
            onChange={set('offerEndsAt')}
            error={Boolean(errors.offerEndsAt)}
            helperText={errors.offerEndsAt}
            disabled={saving}
          />
          {!errors.offerEndsAt && (
            <Typography variant="caption" color="text.secondary">{windowLine(draft)}</Typography>
          )}
        </Stack>
      )}

      <Stack direction="row" spacing={1} justifyContent="flex-end" sx={{ mt: 'auto' }}>
        <Button color="inherit" startIcon={<UndoIcon />} onClick={onDiscard} disabled={!dirty || saving}>
          Discard
        </Button>
        <Button
          variant="contained"
          startIcon={<SaveIcon />}
          onClick={onSave}
          disabled={!dirty || Object.keys(errors).length > 0 || saving}
        >
          {saving ? 'Saving…' : 'Save'}
        </Button>
      </Stack>
    </Paper>
  )
}

const AdminExamFeesPage = () => {
  const [policies, setPolicies] = useState(null)
  const [drafts, setDrafts] = useState({})
  const [loadError, setLoadError] = useState('')
  const [savingLevel, setSavingLevel] = useState(null)
  const [feedback, setFeedback] = useState(null)

  const load = useCallback(async () => {
    setLoadError('')
    try {
      const res = await adminAPI.getFeePolicies()
      const list = res.data.data || []
      setPolicies(list)
      setDrafts(Object.fromEntries(list.map((policy) => [policy.certificationLevel, toDraft(policy)])))
    } catch (err) {
      setLoadError(errorMessage(err, 'Failed to load exam fees'))
    }
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const handleSave = async (policy) => {
    const level = policy.certificationLevel
    const draft = drafts[level]
    setSavingLevel(level)
    try {
      const res = await adminAPI.updateFeePolicy(level, {
        baseFee: Number(draft.baseFee),
        // Turning the switch off sends no offer price, which removes the offer,
        // its name and its dates together.
        offerFee: draft.offerOn ? Number(draft.offerFee) : null,
        offerLabel: draft.offerOn ? draft.offerLabel.trim() || null : null,
        offerStartsAt: draft.offerOn ? toIso(draft.offerStartsAt) : null,
        offerEndsAt: draft.offerOn ? toIso(draft.offerEndsAt) : null,
        version: policy.version
      })
      const saved = res.data.data
      setPolicies((prev) => prev.map((item) => (item.certificationLevel === level ? saved : item)))
      setDrafts((prev) => ({ ...prev, [level]: toDraft(saved) }))
      setFeedback({
        severity: 'success',
        msg: `${level} saved — candidates paying now are charged ${rupees(saved.currentFee)}`
      })
    } catch (err) {
      // A 409 is another admin's save landing first; the useful next step is to see it.
      setFeedback({
        severity: 'error',
        msg: errorMessage(err, `Failed to save the ${level} fee`),
        reload: err.response?.status === 409
      })
    } finally {
      setSavingLevel(null)
    }
  }

  let body
  if (loadError) {
    body = (
      <Alert severity="error" action={<Button color="inherit" size="small" onClick={load}>Retry</Button>}>
        {loadError}
      </Alert>
    )
  } else if (!policies) {
    body = (
      <Grid container spacing={2}>
        {[0, 1, 2].map((i) => (
          <Grid item xs={12} md={4} key={i}>
            <Skeleton variant="rounded" height={320} />
          </Grid>
        ))}
      </Grid>
    )
  } else {
    body = (
      <Grid container spacing={2}>
        {policies.map((policy) => (
          <Grid item xs={12} md={4} key={policy.certificationLevel}>
            <LevelCard
              policy={policy}
              draft={drafts[policy.certificationLevel]}
              onChange={(value) => setDrafts((prev) => ({ ...prev, [policy.certificationLevel]: value }))}
              onDiscard={() => setDrafts((prev) => ({ ...prev, [policy.certificationLevel]: toDraft(policy) }))}
              onSave={() => handleSave(policy)}
              saving={savingLevel === policy.certificationLevel}
            />
          </Grid>
        ))}
      </Grid>
    )
  }

  return (
    <Box>
      <PageHeader
        title="Exam Fees"
        subtitle="Set the exam fee at each certification level, and run offer prices for a limited time"
      />

      <Alert severity="info" variant="outlined" sx={{ mb: 2 }}>
        The offer price applies automatically between its start and end, and the regular fee returns when it
        ends. A candidate is charged the price in force when they press Pay — payments already made, or already
        opened, keep their amount. All fees are in Indian Rupees.
      </Alert>

      {body}

      <Snackbar
        open={Boolean(feedback)}
        autoHideDuration={feedback?.reload ? null : 5000}
        onClose={(_, reason) => {
          if (reason !== 'clickaway') setFeedback(null)
        }}
        anchorOrigin={{ vertical: 'top', horizontal: 'center' }}
      >
        {feedback && (
          <Alert
            severity={feedback.severity}
            onClose={() => setFeedback(null)}
            action={feedback.reload ? (
              <Button
                color="inherit"
                size="small"
                onClick={() => {
                  setFeedback(null)
                  load()
                }}
              >
                Reload
              </Button>
            ) : undefined}
          >
            {feedback.msg}
          </Alert>
        )}
      </Snackbar>
    </Box>
  )
}

export default AdminExamFeesPage

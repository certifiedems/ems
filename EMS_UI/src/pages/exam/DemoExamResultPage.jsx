// ems_frontend/src/pages/exam/DemoExamResultPage.jsx
import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import {
  Alert, Box, Button, Chip, CircularProgress, Grid, LinearProgress, Paper, Stack, Typography
} from '@mui/material'
import { demoExamAPI } from '../../api/demoExamAPI'
import PageHeader from '../../components/common/PageHeader'
import StatCard from '../../components/common/StatCard'
import { tokens } from '../../styles/tokens'
import CheckCircleIcon from '@mui/icons-material/CheckCircleRounded'
import CancelIcon from '@mui/icons-material/CancelRounded'
import QuizIcon from '@mui/icons-material/QuizRounded'
import DoneAllIcon from '@mui/icons-material/DoneAllRounded'
import ReplayIcon from '@mui/icons-material/ReplayRounded'
import SchoolIcon from '@mui/icons-material/SchoolRounded'

const sameOption = (a, b) => String(a).trim().toLowerCase() === String(b).trim().toLowerCase()
const includesOption = (list, option) => (list || []).some((item) => sameOption(item, option))

/** One question in the answer review: every option, with the right and chosen ones marked. */
const ReviewItem = ({ item }) => {
  const status = !item.answered ? 'Not answered' : (item.correct ? 'Correct' : 'Incorrect')
  const statusColor = !item.answered ? 'default' : (item.correct ? 'success' : 'error')
  return (
    <Paper sx={{ p: { xs: 2, md: 2.5 } }}>
      <Stack direction="row" justifyContent="space-between" alignItems="flex-start" spacing={2} sx={{ mb: 1.5 }}>
        <Typography fontWeight={600}>
          {item.questionNumber}. {item.questionText}
        </Typography>
        <Chip size="small" color={statusColor} label={status} sx={{ flexShrink: 0 }} />
      </Stack>
      {item.questionType === 'MULTIPLE_CHOICE' && (
        <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mb: 1 }}>
          Multiple choice: every correct option had to be selected.
        </Typography>
      )}
      <Stack spacing={0.75}>
        {item.options.map((option) => {
          const isCorrect = includesOption(item.correctOptions, option)
          const isSelected = includesOption(item.selectedOptions, option)
          const border = isCorrect
            ? 'rgba(63,211,160,.55)'
            : (isSelected ? 'rgba(248,113,113,.55)' : tokens.line)
          const background = isCorrect
            ? 'rgba(63,211,160,.10)'
            : (isSelected ? 'rgba(248,113,113,.10)' : 'transparent')
          return (
            <Stack
              key={option}
              direction="row"
              alignItems="center"
              justifyContent="space-between"
              spacing={1}
              sx={{ px: 1.5, py: 1, borderRadius: 1, border: `1px solid ${border}`, background }}
            >
              <Typography variant="body2">{option}</Typography>
              <Stack direction="row" spacing={0.5} sx={{ flexShrink: 0 }}>
                {isSelected && <Chip size="small" variant="outlined" label="Your answer" />}
                {isCorrect && <Chip size="small" color="success" label="Correct answer" />}
              </Stack>
            </Stack>
          )
        })}
      </Stack>
    </Paper>
  )
}

const DemoExamResultPage = () => {
  const navigate = useNavigate()
  const { sessionToken } = useParams()
  const [result, setResult] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    let mounted = true
    ;(async () => {
      try {
        const res = await demoExamAPI.getResult(sessionToken)
        if (mounted) setResult(res.data.data)
      } catch (err) {
        if (mounted) setError(err.response?.data?.message || 'Could not load your demo result.')
      } finally {
        if (mounted) setLoading(false)
      }
    })()
    return () => { mounted = false }
  }, [sessionToken])

  if (loading) {
    return (
      <Box sx={{ display: 'grid', placeItems: 'center', minHeight: 300 }}>
        <CircularProgress />
      </Box>
    )
  }

  if (error || !result) {
    return (
      <Box>
        <PageHeader title="Demo Result" />
        <Alert severity="error" sx={{ mb: 2 }}>{error || 'Result not available.'}</Alert>
        <Button variant="outlined" onClick={() => navigate('/demo-exam')}>Back to demo exam</Button>
      </Box>
    )
  }

  const percentage = Number(result.percentage || 0)
  const passed = Boolean(result.passed)
  const review = result.review || []
  const wrong = review.filter((item) => item.answered && !item.correct).length

  return (
    <Box>
      <PageHeader
        title="Demo Result"
        subtitle={`${result.certificationLevel} demo · practice only, not an exam attempt`}
      />

      <Grid container spacing={3}>
        <Grid item xs={12}>
          <Paper
            sx={{
              p: { xs: 3, md: 4 },
              textAlign: 'center',
              background: passed
                ? 'linear-gradient(150deg, rgba(14,77,60,.65), rgba(4,20,14,.95))'
                : 'linear-gradient(150deg, rgba(120,26,26,.45), rgba(20,6,6,.95))',
              border: `1px solid ${passed ? 'rgba(63,211,160,.34)' : 'rgba(248,113,113,.34)'}`
            }}
          >
            {passed
              ? <CheckCircleIcon sx={{ fontSize: 64, color: 'success.main' }} />
              : <CancelIcon sx={{ fontSize: 64, color: 'error.main' }} />}
            <Typography variant="h4" fontWeight={800} sx={{ mt: 1 }}>
              {passed ? 'You passed the demo!' : 'Not quite there yet'}
            </Typography>
            <Typography variant="h6" color="text.secondary">
              Score {percentage}% · pass mark {Number(result.passingPercentage)}%
            </Typography>
            <Box sx={{ maxWidth: 400, mx: 'auto', mt: 2 }}>
              <LinearProgress
                variant="determinate"
                value={Math.min(percentage, 100)}
                color={passed ? 'success' : 'error'}
                sx={{ height: 10, borderRadius: 5 }}
              />
            </Box>
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5} justifyContent="center" sx={{ mt: 3 }}>
              <Button
                variant="contained"
                startIcon={<SchoolIcon />}
                onClick={() => navigate('/exams', { state: { level: result.certificationLevel } })}
              >
                Apply for the real {result.certificationLevel} exam
              </Button>
              <Button variant="outlined" startIcon={<ReplayIcon />} onClick={() => navigate('/demo-exam')}>
                Try another demo
              </Button>
            </Stack>
          </Paper>
        </Grid>

        <Grid item xs={6} md={3}>
          <StatCard title="Questions" value={result.totalQuestions} icon={<QuizIcon />} />
        </Grid>
        <Grid item xs={6} md={3}>
          <StatCard title="Attempted" value={result.attemptedQuestions} icon={<DoneAllIcon />} tone="info" />
        </Grid>
        <Grid item xs={6} md={3}>
          <StatCard title="Correct" value={result.correctAnswers} icon={<CheckCircleIcon />} tone="green" />
        </Grid>
        <Grid item xs={6} md={3}>
          <StatCard title="Wrong" value={wrong} icon={<CancelIcon />} tone="danger" />
        </Grid>

        <Grid item xs={12}>
          <Typography variant="h6" fontWeight={700} sx={{ mb: 1.5 }}>Answer review</Typography>
          <Stack spacing={2}>
            {review.map((item) => <ReviewItem key={item.questionId} item={item} />)}
          </Stack>
        </Grid>
      </Grid>
    </Box>
  )
}

export default DemoExamResultPage

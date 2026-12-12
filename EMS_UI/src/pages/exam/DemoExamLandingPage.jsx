// ems_frontend/src/pages/exam/DemoExamLandingPage.jsx
import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  Alert, Box, Button, Card, CardActions, CardContent, Chip, Grid, Paper, Skeleton, Stack, Typography
} from '@mui/material'
import { demoExamAPI } from '../../api/demoExamAPI'
import PageHeader from '../../components/common/PageHeader'
import { tokens } from '../../styles/tokens'
import PlayArrowIcon from '@mui/icons-material/PlayArrowRounded'
import ReplayIcon from '@mui/icons-material/ReplayRounded'
import TimerIcon from '@mui/icons-material/TimerOutlined'
import QuizIcon from '@mui/icons-material/QuizOutlined'
import FlagIcon from '@mui/icons-material/FlagOutlined'

const LEVEL_TITLES = {
  L1: 'Level 1 – Foundation',
  L2: 'Level 2 – Intermediate',
  L3: 'Level 3 – Advanced'
}

/** What the demo is for, so candidates know a practice warning isn't a real strike. */
const DEMO_FACTS = [
  'The same exam screen as the real exam: timer, question palette, mark for review and autosave.',
  'The same camera, microphone, fullscreen and screen-share checks, so you can test your setup.',
  'Practice mode only: nothing is recorded and your demo will never be ended by a warning.',
  'Free and doesn’t count as an attempt. You get your score and the correct answers at the end.'
]

const Fact = ({ icon, children }) => (
  <Stack direction="row" spacing={0.75} alignItems="center">
    {icon}
    <Typography variant="body2" color="text.secondary">{children}</Typography>
  </Stack>
)

const DemoExamLandingPage = () => {
  const navigate = useNavigate()
  const [levels, setLevels] = useState(null)
  const [history, setHistory] = useState([])
  const [error, setError] = useState('')

  useEffect(() => {
    let mounted = true
    ;(async () => {
      try {
        const [levelsRes, historyRes] = await Promise.all([
          demoExamAPI.getLevels(),
          demoExamAPI.getHistory().catch(() => ({ data: { data: [] } }))
        ])
        if (mounted) {
          setLevels(levelsRes.data.data || [])
          setHistory(historyRes.data.data || [])
        }
      } catch (err) {
        if (mounted) {
          setError(err.response?.data?.message || 'Could not load the demo exam. Please try again.')
          setLevels([])
        }
      }
    })()
    return () => { mounted = false }
  }, [])

  return (
    <Box>
      <PageHeader
        title="Demo Exam"
        subtitle="Try the exam for free before you book the real one"
      />

      <Paper sx={{ p: { xs: 2, md: 3 }, mb: 3 }}>
        <Typography variant="h6" fontWeight={700} gutterBottom>What to expect</Typography>
        <Stack component="ul" spacing={0.75} sx={{ m: 0, pl: 2.5 }}>
          {DEMO_FACTS.map((fact) => (
            <Typography component="li" variant="body2" color="text.secondary" key={fact}>{fact}</Typography>
          ))}
        </Stack>
        <Alert severity="info" sx={{ mt: 2 }}>
          Use a laptop or desktop with Chrome or Edge, and allow camera and microphone access when asked.
        </Alert>
      </Paper>

      {error && <Alert severity="error" sx={{ mb: 3 }}>{error}</Alert>}

      <Grid container spacing={3}>
        {levels === null
          ? [0, 1, 2].map((i) => (
            <Grid item xs={12} md={4} key={i}>
              <Skeleton variant="rounded" height={220} />
            </Grid>
          ))
          : levels.map((item) => {
            const running = Boolean(item.runningSessionToken)
            const outOfStarts = !running && item.startsLeftToday <= 0
            const disabled = !item.available || outOfStarts
            return (
              <Grid item xs={12} md={4} key={item.level}>
                <Card sx={{ height: '100%', display: 'flex', flexDirection: 'column' }}>
                  <CardContent sx={{ flex: 1 }}>
                    <Stack direction="row" justifyContent="space-between" alignItems="center" sx={{ mb: 1 }}>
                      <Typography variant="h6" fontWeight={700}>{LEVEL_TITLES[item.level] || item.level}</Typography>
                      {running && <Chip size="small" color="warning" label="In progress" />}
                    </Stack>
                    {item.available ? (
                      <Stack spacing={0.75} sx={{ mt: 1.5 }}>
                        <Fact icon={<QuizIcon fontSize="small" sx={{ color: tokens.muted }} />}>
                          {item.questionCount} questions
                        </Fact>
                        <Fact icon={<TimerIcon fontSize="small" sx={{ color: tokens.muted }} />}>
                          {item.durationMinutes} minutes
                        </Fact>
                        <Fact icon={<FlagIcon fontSize="small" sx={{ color: tokens.muted }} />}>
                          Pass mark {Number(item.passingPercentage)}%
                        </Fact>
                        <Typography variant="caption" color="text.secondary" sx={{ pt: 0.5 }}>
                          {outOfStarts
                            ? 'You’ve used today’s demo attempts for this level. Try again tomorrow.'
                            : `${item.startsLeftToday} demo attempt${item.startsLeftToday === 1 ? '' : 's'} left today`}
                        </Typography>
                      </Stack>
                    ) : (
                      <Typography variant="body2" color="text.secondary" sx={{ mt: 1.5 }}>
                        The demo for this level isn’t available yet.
                      </Typography>
                    )}
                  </CardContent>
                  <CardActions sx={{ p: 2, pt: 0 }}>
                    <Button
                      fullWidth
                      variant="contained"
                      disabled={disabled}
                      startIcon={running ? <ReplayIcon /> : <PlayArrowIcon />}
                      onClick={() => navigate(`/demo-exam/${item.level}`)}
                    >
                      {running ? 'Resume demo' : 'Start demo'}
                    </Button>
                  </CardActions>
                </Card>
              </Grid>
            )
          })}
      </Grid>

      {history.length > 0 && (
        <Paper sx={{ p: { xs: 2, md: 3 }, mt: 3 }}>
          <Typography variant="h6" fontWeight={700} gutterBottom>Your recent demos</Typography>
          <Stack spacing={1}>
            {history.map((item) => (
              <Stack
                key={item.sessionToken}
                direction={{ xs: 'column', sm: 'row' }}
                justifyContent="space-between"
                alignItems={{ xs: 'flex-start', sm: 'center' }}
                spacing={1}
                sx={{ py: 1, borderBottom: `1px solid ${tokens.line}` }}
              >
                <Box>
                  <Typography fontWeight={600}>
                    {item.certificationLevel} demo · {Number(item.percentage)}%
                  </Typography>
                  <Typography variant="caption" color="text.secondary">
                    {item.submittedAt ? new Date(item.submittedAt).toLocaleString() : ''}
                    {' · '}{item.correctAnswers}/{item.totalQuestions} correct
                  </Typography>
                </Box>
                <Stack direction="row" spacing={1} alignItems="center">
                  <Chip
                    size="small"
                    color={item.passed ? 'success' : 'default'}
                    label={item.passed ? 'Passed' : 'Not passed'}
                  />
                  <Button size="small" onClick={() => navigate(`/demo-exam/result/${item.sessionToken}`)}>
                    Review
                  </Button>
                </Stack>
              </Stack>
            ))}
          </Stack>
        </Paper>
      )}
    </Box>
  )
}

export default DemoExamLandingPage

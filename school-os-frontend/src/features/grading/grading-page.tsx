import { useState } from 'react'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { Tabs } from '@/components/ui/controls'
import { PageHeader } from '@/components/ui/states'
import { ScoresTab } from './scores-tab'
import { SetupTab } from './setup-tab'
import { GradeScaleTab } from './grade-scale-tab'

type Tab = 'scores' | 'setup' | 'scale'

export function GradingPage() {
  const { has } = usePermissions()
  const tabs = ([
    has('SCORE_VIEW') && { value: 'scores' as Tab, label: 'Enter scores' },
    has('ASSESSMENT_VIEW') && { value: 'setup' as Tab, label: 'Assessment setup' },
    has('GRADE_SCALE_VIEW') && { value: 'scale' as Tab, label: 'Grade scale' },
  ].filter(Boolean)) as { value: Tab; label: string }[]
  const [tab, setTab] = useState<Tab>(has('SCORE_CREATE') || has('SCORE_UPLOAD') ? 'scores' : tabs[0]?.value ?? 'setup')
  const current = tabs.some((t) => t.value === tab) ? tab : tabs[0]?.value
  return (
    <>
      <PageHeader title="Scores & grading" description="Set up how students are assessed, enter their scores, and decide how marks turn into grades." />
      <Tabs label="Grading sections" value={current ?? 'scores'} onChange={setTab} tabs={tabs} />
      {current === 'scores' && <ScoresTab goToSetup={() => setTab('setup')} />}
      {current === 'setup' && <SetupTab />}
      {current === 'scale' && <GradeScaleTab />}
    </>
  )
}

import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Badge, Card, Field, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { useWorkspace } from '@/stores/workspace'
import { useAuth } from '@/stores/auth'
import {
  QUESTION_TYPES,
  searchQuestionBankQuestions,
  type QuestionBankQuestion,
  type QuestionType,
} from './question-bank-api'
import { questionPromptPreview, questionStatusTone, questionTypeLabel } from './question-bank-model'

const PAGE_SIZE = 20

export function QuestionBankPage() {
  const branchId = useWorkspace((state) => state.activeBranchId)
  const tenantSlug = useAuth((state) => state.tenantSlug)
  const [search, setSearch] = useState('')
  const [type, setType] = useState<QuestionType | ''>('')
  const [difficulty, setDifficulty] = useState('')
  const [page, setPage] = useState(0)
  const normalizedSearch = search.trim()
  const normalizedDifficulty = difficulty.trim()

  const questionsQuery = useQuery({
    queryKey: ['question-bank', 'questions', tenantSlug, branchId, normalizedSearch, type, normalizedDifficulty, page],
    queryFn: () => searchQuestionBankQuestions({
      q: normalizedSearch || undefined,
      type: type || undefined,
      difficulty: normalizedDifficulty || undefined,
      page,
      size: PAGE_SIZE,
    }),
  })

  const columns: Column<QuestionBankQuestion>[] = [
    {
      header: 'Question',
      primary: true,
      cell: (question) => (
        <div>
          <p className="line-clamp-2 font-medium text-ink">
            {questionPromptPreview(question.prompt) || 'Rich-content question'}
          </p>
          <p className="mt-1 text-xs text-ink-3">Version {question.versionNumber}</p>
        </div>
      ),
    },
    {
      header: 'Type',
      cell: (question) => questionTypeLabel(question.questionType),
    },
    {
      header: 'Marks',
      cell: (question) => String(question.maxMarks),
    },
    {
      header: 'Difficulty',
      cell: (question) => question.difficulty || 'Not set',
    },
    {
      header: 'Status',
      cell: (question) => (
        <Badge tone={questionStatusTone(question.versionStatus)}>
          {question.versionStatus.toLowerCase().replaceAll('_', ' ')}
        </Badge>
      ),
    },
  ]

  const questions = questionsQuery.data?.content ?? []

  return (
    <>
      <PageHeader
        title="Question bank"
        description="Browse questions available to you. Answer keys and marking rules are not shown in this list."
      />

      <Card className="mb-5 p-4">
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          <Field id="question-bank-search" label="Search questions">
            {(attributes) => (
              <Input
                {...attributes}
                value={search}
                placeholder="Search question text"
                onChange={(event) => {
                  setSearch(event.target.value)
                  setPage(0)
                }}
              />
            )}
          </Field>
          <Field id="question-bank-type" label="Question type">
            {(attributes) => (
              <Select
                {...attributes}
                value={type}
                onChange={(event) => {
                  setType(QUESTION_TYPES.find((questionType) => questionType === event.target.value) ?? '')
                  setPage(0)
                }}
              >
                <option value="">All types</option>
                {QUESTION_TYPES.map((questionType) => (
                  <option key={questionType} value={questionType}>
                    {questionTypeLabel(questionType)}
                  </option>
                ))}
              </Select>
            )}
          </Field>
          <Field id="question-bank-difficulty" label="Difficulty">
            {(attributes) => (
              <Input
                {...attributes}
                value={difficulty}
                placeholder="Any school-defined label"
                onChange={(event) => {
                  setDifficulty(event.target.value)
                  setPage(0)
                }}
              />
            )}
          </Field>
        </div>
      </Card>

      {questionsQuery.isError ? (
        <ErrorState error={questionsQuery.error} onRetry={() => questionsQuery.refetch()} />
      ) : !questionsQuery.isPending && questions.length === 0 ? (
        <EmptyState
          title={normalizedSearch || type || normalizedDifficulty ? 'No questions match these filters' : 'No questions available'}
          description="Try changing or clearing the filters."
        />
      ) : (
        <DataTable
          columns={columns}
          rows={questions}
          rowKey={(question) => question.id}
          loading={questionsQuery.isPending}
        />
      )}

      <Pagination
        page={page}
        meta={questionsQuery.data?.page}
        size={PAGE_SIZE}
        onPage={setPage}
      />
    </>
  )
}

import { useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, createFileRoute } from '@tanstack/react-router'

import { api } from '#/api/client'
import type { components } from '#/api/schema.gen'
import {
  ArrowLeftIcon,
  CheckCircleIcon,
  FileIcon,
  LoaderIcon,
  PlusIcon,
  RefreshIcon,
  SendIcon,
  TrashIcon,
  XCircleIcon,
} from '#/components/icons'

export const Route = createFileRoute('/projects/$projectId')({
  component: ProjectDetail,
})

type DocumentStatus = components['schemas']['DocumentResponse']['status']
type DocumentStage = components['schemas']['DocumentResponse']['stage']

type Source = {
  index: number
  documentId: string
  filename: string
  page: number | null
  chunkIndex: number | null
  score: number | null
  excerpt: string
}

const PENDING = 'PENDING'
const FAILED = 'FAILED'

/** Pipeline steps in execution order; READY means every step is done. */
const STEPS = ['UPLOADED', 'EXTRACTING', 'CHUNKING', 'EMBEDDING'] as const

const STAGE_LABEL: Record<DocumentStage, string> = {
  UPLOADED: 'Queued',
  EXTRACTING: 'Extracting…',
  CHUNKING: 'Chunking…',
  EMBEDDING: 'Embedding…',
  READY: 'Ready',
}

type StepState = 'done' | 'active' | 'failed' | 'pending'

function stepState(
  index: number,
  current: number,
  status: DocumentStatus,
): StepState {
  if (index < current) return 'done'
  if (index > current) return 'pending'
  if (status === FAILED) return 'failed'
  return status === 'READY' ? 'done' : 'active'
}

/** Four dots: where the ingestion stands, without a second row of text. */
function StageDots({
  status,
  stage,
}: {
  status: DocumentStatus
  stage: DocumentStage
}) {
  const current = stage === 'READY' ? STEPS.length : STEPS.indexOf(stage)
  return (
    <span
      className="stage-dots"
      role="img"
      aria-label={`Stage: ${STAGE_LABEL[stage]}`}
    >
      {STEPS.map((step, index) => (
        <span
          key={step}
          className="stage-dot"
          data-state={stepState(index, current, status)}
        />
      ))}
    </span>
  )
}

function StatusIcon({ status }: { status: DocumentStatus }) {
  return (
    <span className="doc-icon" data-status={status}>
      {status === 'READY' && <CheckCircleIcon />}
      {status === PENDING && <LoaderIcon />}
      {status === FAILED && <XCircleIcon />}
    </span>
  )
}

function ProjectDetail() {
  const { projectId } = Route.useParams()
  const queryClient = useQueryClient()
  const fileInput = useRef<HTMLInputElement>(null)

  const [question, setQuestion] = useState('')
  const [answer, setAnswer] = useState('')
  const [sources, setSources] = useState<Source[]>([])
  const [asking, setAsking] = useState(false)
  const [askError, setAskError] = useState<string | null>(null)

  const project = useQuery({
    queryKey: ['project', projectId],
    queryFn: async () => {
      const { data } = await api.GET('/api/projects/{id}', {
        params: { path: { id: projectId } },
      })
      if (!data) throw new Error('Project not found')
      return data
    },
  })

  const documents = useQuery({
    queryKey: ['documents', projectId],
    queryFn: async () => {
      const { data } = await api.GET('/api/projects/{projectId}/documents', {
        params: { path: { projectId }, query: { page: 0, size: 100 } },
      })
      if (!data) throw new Error('Could not load documents')
      return data
    },
    // Poll while an ingestion runs: stages advance one at a time.
    refetchInterval: (query) =>
      query.state.data?.items.some((item) => item.status === PENDING)
        ? 2000
        : false,
  })

  const upload = useMutation({
    mutationFn: async (selected: File) => {
      const { data } = await api.POST('/api/projects/{projectId}/documents', {
        params: { path: { projectId } },
        // openapi-typescript types binary parts as string; openapi-fetch sends the File as-is
        // once the body is turned into a FormData by the serializer below.
        body: { file: selected } as unknown as { file: string },
        bodySerializer: (body) => {
          const form = new FormData()
          form.append('file', (body as unknown as { file: Blob }).file)
          return form
        },
      })
      if (!data) throw new Error('Upload failed')
      return data
    },
    onSuccess: () => {
      if (fileInput.current) fileInput.current.value = ''
      queryClient.invalidateQueries({ queryKey: ['documents', projectId] })
    },
  })

  const reprocess = useMutation({
    mutationFn: async (documentId: string) => {
      const { response } = await api.POST(
        '/api/projects/{projectId}/documents/{documentId}/reprocess',
        { params: { path: { projectId, documentId } } },
      )
      if (!response.ok) throw new Error('Could not restart ingestion')
    },
    onSuccess: () =>
      queryClient.invalidateQueries({ queryKey: ['documents', projectId] }),
  })

  const remove = useMutation({
    mutationFn: async (documentId: string) => {
      const { response } = await api.DELETE(
        '/api/projects/{projectId}/documents/{documentId}',
        { params: { path: { projectId, documentId } } },
      )
      if (!response.ok) throw new Error('Could not delete the document')
    },
    onSuccess: () =>
      queryClient.invalidateQueries({ queryKey: ['documents', projectId] }),
  })

  /**
   * The answer is streamed as SSE, which openapi-fetch does not expose: plain fetch plus a
   * ReadableStream keeps the same origin and the same /api prefix.
   */
  async function ask(submitEvent: FormEvent) {
    submitEvent.preventDefault()
    const trimmed = question.trim()
    if (!trimmed || asking) return

    setAsking(true)
    setAnswer('')
    setSources([])
    setAskError(null)
    let accumulated = ''

    try {
      const response = await fetch(`/api/projects/${projectId}/ask`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ question: trimmed }),
      })
      if (!response.ok || !response.body) {
        throw new Error(`HTTP ${response.status}`)
      }

      const reader = response.body.getReader()
      const decoder = new TextDecoder()
      let buffer = ''

      for (;;) {
        const { value, done } = await reader.read()
        if (done) break
        buffer += decoder.decode(value, { stream: true }).replace(/\r\n/g, '\n')

        let boundary = buffer.indexOf('\n\n')
        while (boundary >= 0) {
          const frame = buffer.slice(0, boundary)
          buffer = buffer.slice(boundary + 2)
          handleFrame(frame)
          boundary = buffer.indexOf('\n\n')
        }
      }
    } catch (error) {
      setAskError(
        error instanceof Error ? error.message : 'The question failed',
      )
    } finally {
      setAsking(false)
    }

    function handleFrame(frame: string) {
      const lines = frame.split('\n')
      const event = lines
        .find((line) => line.startsWith('event:'))
        ?.slice(6)
        .trim()
      const data = lines
        .filter((line) => line.startsWith('data:'))
        .map((line) => line.slice(5).trimStart())
        .join('\n')
      if (!event || !data) return

      if (event === 'token') {
        accumulated += (JSON.parse(data) as { text: string }).text
        setAnswer(accumulated)
      } else if (event === 'sources') {
        setSources(JSON.parse(data) as Source[])
      } else if (event === 'error') {
        setAskError((JSON.parse(data) as { message: string }).message)
      }
    }
  }

  const items = documents.data?.items ?? []
  const total = documents.data?.totalElements ?? 0
  const ingesting = items.some((item) => item.status === PENDING)

  return (
    <main className="project-page">
      <header className="project-header">
        <Link to="/projects" className="back-link">
          <ArrowLeftIcon />
          Projects
        </Link>
        <div className="project-title">
          <h1>{project.data?.name ?? 'Project'}</h1>
          <span className="project-count">
            {total} {total === 1 ? 'document' : 'documents'}
          </span>
        </div>
        <p className="project-intro">
          Add documents on the left, then ask questions on the right. Answers
          are grounded in these documents and cite their sources.
        </p>
      </header>

      <div className="project-columns">
        <aside className="pane documents-pane">
          <div className="pane-header">
            <h2>Documents</h2>
            <button
              type="button"
              className="button button-small"
              disabled={upload.isPending}
              onClick={() => fileInput.current?.click()}
            >
              <PlusIcon />
              {upload.isPending ? 'Uploading…' : 'Add'}
            </button>
            <input
              ref={fileInput}
              type="file"
              accept=".pdf,.txt,.md"
              hidden
              onChange={(event) => {
                const selected = event.target.files?.[0]
                if (selected) upload.mutate(selected)
              }}
            />
          </div>

          {upload.isError && (
            <p className="pane-error">
              {upload.error instanceof Error
                ? upload.error.message
                : 'Upload failed'}
            </p>
          )}

          <ul className="documents-list">
            {documents.isPending && <li className="list-empty">Loading…</li>}
            {documents.isError && (
              <li className="list-empty">
                Could not load documents:{' '}
                {documents.error instanceof Error
                  ? documents.error.message
                  : 'unknown error'}
              </li>
            )}
            {documents.data && items.length === 0 && (
              <li className="list-empty">
                <FileIcon />
                <span>No documents yet. Add a PDF, .txt or .md file.</span>
              </li>
            )}
            {items.map((document) => (
              <li
                key={document.id}
                className="document-item"
                data-status={document.status}
              >
                <StatusIcon status={document.status} />
                <div className="doc-body">
                  <span className="doc-name" title={document.filename}>
                    {document.filename}
                  </span>
                  <span className="doc-meta">
                    {document.status === PENDING && STAGE_LABEL[document.stage]}
                    {document.status === 'READY' &&
                      `${document.chunkCount ?? 0} chunks`}
                    {document.status === FAILED && 'Ingestion failed'}
                    <StageDots
                      status={document.status}
                      stage={document.stage}
                    />
                  </span>
                  {document.error && (
                    <span className="doc-error" title={document.error}>
                      {document.error}
                    </span>
                  )}
                </div>
                <div className="doc-actions">
                  {document.status !== PENDING && (
                    <button
                      type="button"
                      className="icon-button"
                      title={document.status === FAILED ? 'Retry' : 'Re-run'}
                      aria-label={
                        document.status === FAILED ? 'Retry' : 'Re-run'
                      }
                      disabled={reprocess.isPending}
                      onClick={() => reprocess.mutate(document.id)}
                    >
                      <RefreshIcon />
                    </button>
                  )}
                  <button
                    type="button"
                    className="icon-button icon-button-danger"
                    title="Delete"
                    aria-label="Delete"
                    disabled={remove.isPending}
                    onClick={() => remove.mutate(document.id)}
                  >
                    <TrashIcon />
                  </button>
                </div>
              </li>
            ))}
          </ul>
          {ingesting && <p className="pane-footer">Ingestion in progress…</p>}
        </aside>

        <section className="pane ask-pane">
          <div className="pane-header">
            <h2>Ask</h2>
            {sources.length > 0 && (
              <span className="project-count">{sources.length} sources</span>
            )}
          </div>

          <div className="ask-scroll">
            {!answer && !asking && !askError && (
              <p className="ask-empty">
                Ask anything about this project&apos;s documents. The answer
                streams here, followed by the passages it relies on.
              </p>
            )}

            {askError && <p className="form-error">{askError}</p>}

            {(answer || asking) && (
              <div className="answer">
                {answer}
                {asking && <span className="cursor" aria-hidden="true" />}
              </div>
            )}

            {sources.length > 0 && (
              <ol className="sources">
                {sources.map((source) => (
                  <li key={source.index}>
                    <span className="source-head">
                      <span className="source-index">[{source.index}]</span>
                      <span className="source-name">{source.filename}</span>
                      {source.page != null && <span>page {source.page}</span>}
                      {source.score != null && (
                        <span className="source-score">
                          {Math.round(source.score * 100)}%
                        </span>
                      )}
                    </span>
                    <span className="source-excerpt">{source.excerpt}</span>
                  </li>
                ))}
              </ol>
            )}
          </div>

          <form className="ask-form" onSubmit={ask}>
            <input
              type="text"
              value={question}
              maxLength={2000}
              placeholder="Ask a question about these documents…"
              aria-label="Question"
              onChange={(event) => setQuestion(event.target.value)}
            />
            <button
              type="submit"
              className="button button-primary"
              disabled={asking || !question.trim()}
            >
              <SendIcon />
              {asking ? 'Thinking…' : 'Ask'}
            </button>
          </form>
        </section>
      </div>
    </main>
  )
}

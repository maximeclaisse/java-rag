import { useRef, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, createFileRoute } from '@tanstack/react-router'

import { api } from '#/api/client'
import type { components } from '#/api/schema.gen'

export const Route = createFileRoute('/projects/$projectId')({
  component: ProjectDetail,
})

type DocumentStatus = components['schemas']['DocumentResponse']['status']
type DocumentStage = components['schemas']['DocumentResponse']['stage']

const PENDING = 'PENDING'
const FAILED = 'FAILED'

/** Pipeline steps in execution order; `READY` means every step is done. */
const STEPS = ['UPLOADED', 'EXTRACTING', 'CHUNKING', 'EMBEDDING'] as const
const STEP_LABELS: Record<(typeof STEPS)[number], string> = {
  UPLOADED: 'Upload',
  EXTRACTING: 'Extraction',
  CHUNKING: 'Chunking',
  EMBEDDING: 'Embedding',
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

function Stepper({
  status,
  stage,
}: {
  status: DocumentStatus
  stage: DocumentStage
}) {
  const current = stage === 'READY' ? STEPS.length : STEPS.indexOf(stage)
  return (
    <ol className="stepper" aria-label="Ingestion progress">
      {STEPS.map((step, index) => (
        <li
          key={step}
          className="step"
          data-state={stepState(index, current, status)}
        >
          <span className="step-dot" aria-hidden="true" />
          <span className="step-label">{STEP_LABELS[step]}</span>
        </li>
      ))}
    </ol>
  )
}

function ProjectDetail() {
  const { projectId } = Route.useParams()
  const queryClient = useQueryClient()
  const fileInput = useRef<HTMLInputElement>(null)
  const [file, setFile] = useState<File | null>(null)

  const project = useQuery({
    queryKey: ['project', projectId],
    queryFn: async () => {
      const { data } = await api.GET('/api/projects/{id}', {
        params: { path: { id: projectId } },
      })
      if (!data) throw new Error('Projet introuvable')
      return data
    },
  })

  const documents = useQuery({
    queryKey: ['documents', projectId],
    queryFn: async () => {
      const { data } = await api.GET('/api/projects/{projectId}/documents', {
        params: { path: { projectId }, query: { page: 0, size: 100 } },
      })
      if (!data) throw new Error('Impossible de charger les documents')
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
      if (!data) throw new Error("L'upload a échoué")
      return data
    },
    onSuccess: () => {
      setFile(null)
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
      if (!response.ok) throw new Error('La relance a échoué')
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
      if (!response.ok) throw new Error('La suppression a échoué')
    },
    onSuccess: () =>
      queryClient.invalidateQueries({ queryKey: ['documents', projectId] }),
  })

  const items = documents.data?.items ?? []
  const ingesting = items.some((item) => item.status === PENDING)

  return (
    <main>
      <p className="breadcrumb">
        <Link to="/projects">← Projects</Link>
      </p>
      <h1>{project.data?.name ?? 'Project'}</h1>
      <p>Upload documents, then ask questions about them (coming next).</p>

      <form
        className="upload-form"
        onSubmit={(event) => {
          event.preventDefault()
          if (file) upload.mutate(file)
        }}
      >
        <input
          ref={fileInput}
          type="file"
          accept=".pdf,.txt,.md"
          aria-label="Document"
          onChange={(event) => setFile(event.target.files?.[0] ?? null)}
        />
        <button
          type="submit"
          className="primary"
          disabled={!file || upload.isPending}
        >
          {upload.isPending ? 'Uploading…' : 'Upload'}
        </button>
      </form>
      <p className="hint">PDF, plain text or Markdown, up to 20 MB.</p>
      {upload.isError && (
        <p className="form-error">
          {upload.error instanceof Error
            ? upload.error.message
            : 'Upload failed'}
        </p>
      )}

      {documents.isPending && <p>Loading…</p>}
      {documents.isError && (
        <p className="form-error">
          Cannot load documents:{' '}
          {documents.error instanceof Error
            ? documents.error.message
            : 'unknown error'}
        </p>
      )}
      {documents.data && items.length === 0 && (
        <p className="empty">No documents yet.</p>
      )}
      {items.length > 0 && (
        <>
          <table className="document-list">
            <thead>
              <tr>
                <th>File</th>
                <th>Pipeline</th>
                <th>Chunks</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {items.map((document) => (
                <tr key={document.id}>
                  <td>
                    <strong>{document.filename}</strong>
                    <time dateTime={document.createdAt}>
                      {new Date(document.createdAt).toLocaleString()}
                    </time>
                    {document.error && (
                      <span className="form-error"> {document.error}</span>
                    )}
                  </td>
                  <td>
                    <Stepper status={document.status} stage={document.stage} />
                  </td>
                  <td>{document.chunkCount ?? '—'}</td>
                  <td className="row-actions">
                    {document.status !== PENDING && (
                      <button
                        type="button"
                        disabled={reprocess.isPending}
                        onClick={() => reprocess.mutate(document.id)}
                      >
                        {document.status === FAILED ? 'Retry' : 'Re-run'}
                      </button>
                    )}
                    <button
                      type="button"
                      className="danger"
                      disabled={remove.isPending}
                      onClick={() => remove.mutate(document.id)}
                    >
                      Delete
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          {ingesting && <p className="hint">Ingestion in progress…</p>}
        </>
      )}
    </main>
  )
}

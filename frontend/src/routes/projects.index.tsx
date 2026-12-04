import { useState } from 'react'
import {
  keepPreviousData,
  useMutation,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query'
import { Link, createFileRoute } from '@tanstack/react-router'

import { api } from '#/api/client'

const PAGE_SIZE = 20

export const Route = createFileRoute('/projects/')({ component: ProjectsPage })

function ProjectsPage() {
  const queryClient = useQueryClient()
  const [name, setName] = useState('')
  const [page, setPage] = useState(0)

  const projects = useQuery({
    // The page is part of the key: one cache entry per page.
    queryKey: ['projects', page],
    queryFn: async () => {
      const { data } = await api.GET('/api/projects', {
        params: { query: { page, size: PAGE_SIZE } },
      })
      if (!data) throw new Error('Le backend a répondu une erreur')
      return data
    },
    // Keep the current page on screen while the next one loads (no "Loading…" flash).
    placeholderData: keepPreviousData,
  })

  const create = useMutation({
    mutationFn: async (projectName: string) => {
      const { data } = await api.POST('/api/projects', {
        body: { name: projectName },
      })
      if (!data) throw new Error('La création a échoué')
      return data
    },
    onSuccess: () => {
      setName('')
      // Newest first: the new project is on the first page.
      setPage(0)
      queryClient.invalidateQueries({ queryKey: ['projects'] })
    },
  })

  const remove = useMutation({
    mutationFn: async (id: string) => {
      const { response } = await api.DELETE('/api/projects/{id}', {
        params: { path: { id } },
      })
      if (!response.ok) throw new Error('La suppression a échoué')
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['projects'] })
      // Deleting the last row of a page leaves it empty: step back one page.
      if (page > 0 && projects.data?.items.length === 1) {
        setPage((current) => Math.max(current - 1, 0))
      }
    },
  })

  const items = projects.data?.items ?? []
  const totalPages = projects.data?.totalPages ?? 0
  const totalElements = projects.data?.totalElements ?? 0

  return (
    <main>
      <p className="breadcrumb">
        <Link to="/">← Java RAG</Link>
      </p>
      <h1>Projects</h1>
      <p>Each project holds its own set of documents you can question.</p>

      <form
        className="projects-form"
        onSubmit={(event) => {
          event.preventDefault()
          const trimmed = name.trim()
          if (trimmed) create.mutate(trimmed)
        }}
      >
        <input
          type="text"
          value={name}
          maxLength={200}
          placeholder="New project name…"
          aria-label="Project name"
          onChange={(event) => setName(event.target.value)}
        />
        <button
          type="submit"
          className="primary"
          disabled={create.isPending || !name.trim()}
        >
          {create.isPending ? 'Creating…' : 'Create'}
        </button>
      </form>
      {create.isError && (
        <p className="form-error">
          {create.error instanceof Error
            ? create.error.message
            : 'Create failed'}
        </p>
      )}

      {projects.isPending && <p>Loading…</p>}
      {projects.isError && (
        <p className="form-error">
          Cannot load projects:{' '}
          {projects.error instanceof Error
            ? projects.error.message
            : 'unknown error'}
        </p>
      )}
      {projects.data && totalElements === 0 && (
        <p className="empty">No projects yet. Create your first one above.</p>
      )}
      {items.length > 0 && (
        <>
          <ul className="project-list">
            {items.map((project) => (
              <li key={project.id}>
                <div>
                  <Link
                    to="/projects/$projectId"
                    params={{ projectId: project.id }}
                  >
                    <strong>{project.name}</strong>
                  </Link>
                  <time dateTime={project.createdAt}>
                    {new Date(project.createdAt).toLocaleString()}
                  </time>
                </div>
                <button
                  type="button"
                  className="danger"
                  disabled={remove.isPending}
                  onClick={() => remove.mutate(project.id)}
                >
                  Delete
                </button>
              </li>
            ))}
          </ul>

          {totalPages > 1 && (
            <nav className="pagination" aria-label="Pagination">
              <button
                type="button"
                disabled={page === 0 || projects.isFetching}
                onClick={() => setPage((current) => Math.max(current - 1, 0))}
              >
                Previous
              </button>
              <span>
                Page {page + 1} of {totalPages} · {totalElements} projects
              </span>
              <button
                type="button"
                disabled={page + 1 >= totalPages || projects.isFetching}
                onClick={() => setPage((current) => current + 1)}
              >
                Next
              </button>
            </nav>
          )}
        </>
      )}
    </main>
  )
}

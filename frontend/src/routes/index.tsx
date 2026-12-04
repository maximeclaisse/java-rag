import { useQuery } from '@tanstack/react-query'
import { Link, createFileRoute } from '@tanstack/react-router'

import { api } from '#/api/client'

export const Route = createFileRoute('/')({ component: Home })

function Home() {
  const status = useQuery({
    queryKey: ['status'],
    queryFn: async () => {
      const { data } = await api.GET('/api/status')
      if (!data) throw new Error('The backend is unreachable')
      return data
    },
    refetchInterval: 10_000,
  })

  const state = status.isError ? 'error' : status.isPending ? 'pending' : 'ok'

  return (
    <main>
      <h1>Java RAG</h1>
      <p>
        Retrieval-augmented generation service written in Java (Spring Boot),
        with a thin React front-end. Work in progress: the RAG pipeline is not
        implemented yet.
      </p>

      <h2>Backend status</h2>
      <p>
        <span className="status" data-state={state}>
          {status.isPending
            ? 'Checking…'
            : status.isError
              ? `Unreachable: ${status.error.message}`
              : `Up (${status.data.status})`}
        </span>
      </p>
      <p>
        This comes from <code>GET /api/status</code> on the Spring Boot backend,
        called through the TypeScript client generated from its OpenAPI
        contract.
      </p>
      <p>
        <Link to="/projects">Manage projects →</Link>
      </p>
    </main>
  )
}

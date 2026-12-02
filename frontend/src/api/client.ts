import createClient from 'openapi-fetch'

import type { paths } from './schema.gen'

// Same origin in every environment: the Vite dev server (development) and nginx (Docker) both
// proxy /api/** to the Spring Boot backend, so there is no CORS and no base URL to configure.
// Paths in the contract already start with /api.
//
// `paths` is generated from the backend's OpenAPI contract (`make openapi`): if a controller
// changes, this file stops type-checking until the contract is regenerated.
export const api = createClient<paths>()

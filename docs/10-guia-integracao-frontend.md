# 10 — Guia de Integração Front-End × Back-End (CHAMA)

Guia prático para conectar o aplicativo front-end (React / Next.js / Vite + TypeScript) à API REST do **CHAMA Backend** respeitando todos os contratos de segurança (**OWASP**), **LGPD (Art. 14 e Art. 18)** e regras de negócio (`V1`–`V9`).

---

## 1. Ambiente, Base URL e Regras de Ouro do Contrato

### URLs e Variável de Ambiente no Front-End
Configure a URL base via variável de ambiente no front-end (nunca hardcoded, sem `/` no final e sem `/api/v1`):
```env
# Vite (Produção na Vercel — https://projeto-chama.vercel.app)
VITE_API_URL=https://projeto-chama.up.railway.app

# Vite (Desenvolvimento local)
VITE_API_URL=http://localhost:8080

# Next.js (alternativa)
NEXT_PUBLIC_API_URL=https://projeto-chama.up.railway.app
```

> **Swagger UI de produção:** `https://projeto-chama.up.railway.app/swagger-ui/index.html` (OpenAPI JSON em `/v3/api-docs`).  
> **CORS:** O back-end aceita apenas origens explícitas resultantes da união entre `FRONTEND_URL` e `CORS_ALLOWED_ORIGINS` (em produção: `https://projeto-chama.vercel.app`; no perfil `dev`: `http://localhost:3000`, `http://localhost:5173` e `https://projeto-chama.vercel.app`) e define `allowCredentials = false`.  
> No `fetch`, **não** use `credentials: "include"` — a autenticação é 100% stateless via header `Authorization: Bearer <access_token>`.

### Regras Inegociáveis de Contrato
1. **JSON sempre em `snake_case`:** tanto nas requisições quanto nas respostas (ex.: `full_name`, `state_uf`, `page_size`, `access_token`).
2. **Sem campos extras (Anti-Mass Assignment):** o Jackson usa `fail-on-unknown-properties=true`. Enviar qualquer chave inesperada (ex.: `role` ou `xp_total` em `PATCH /api/v1/users/me`) retorna **`400 MALFORMED_REQUEST`**. Monte payloads limpos apenas com os campos documentados.
3. **Datas em ISO-8601 UTC:** envie e interprete timestamps com sufixo `Z` (ex.: `"2026-12-10T18:00:00Z"`). Datas civis (`birth_date`) usam `"YYYY-MM-DD"`.
4. **IDs são UUIDv4:** nunca valide IDs como números sequenciais.
5. **Paginação padronizada (`{ items, meta }`):** toda listagem paginada aceita `?page=1&page_size=20` (máximo `100`) e devolve:
   ```json
   {
     "items": [ ... ],
     "meta": { "page": 1, "page_size": 20, "total_items": 42, "total_pages": 3 }
   }
   ```
6. **Envelope único de erro (`ApiErrorResponse`):**
   ```json
   {
     "error": {
       "code": "VALIDATION_ERROR",
       "message": "Os dados enviados são inválidos.",
       "details": [{ "field": "email", "issue": "Formato de e-mail inválido" }],
       "request_id": "req_9f8e7d6c"
     }
   }
   ```
   > **Dica de suporte:** exiba ou permita copiar `error.request_id` em telas de erro inesperado (`500`), sem jamais logar PII (e-mail, senha, token, CNPJ) no console do navegador.

---

## 2. Cliente HTTP em TypeScript com Renovação Segura de Sessão

> [!IMPORTANT]
> **Cuidado Crítico com Refresh Token Rotation (Detecção de Reuso):**  
> O back-end rotaciona o `refresh_token` a cada chamada de `POST /api/v1/auth/refresh`. Se o front-end disparar **duas chamadas simultâneas** para `/refresh` com o mesmo token (ex.: duas requisições de página expiraram juntas), a segunda chamada aciona a **detecção de reuso** e **revoga todas as sessões do usuário**.  
> Por isso, o cliente HTTP abaixo usa uma **promessa única compartilhada (`refreshInFlight`)** para serializar o refresh no navegador.

```ts
// src/lib/apiClient.ts (Vite + React — front-end oficial em https://projeto-chama.vercel.app)
const API_BASE_URL = (
  import.meta.env.VITE_API_URL ?? "http://localhost:8080"
).replace(/\/+$/, "");

export interface ApiFieldIssue {
  field: string;
  issue: string;
}

export interface ApiErrorPayload {
  error: {
    code: string;
    message: string;
    details?: ApiFieldIssue[];
    request_id: string;
  };
}

export class ApiError extends Error {
  constructor(
    public readonly status: number,
    public readonly code: string,
    message: string,
    public readonly requestId: string,
    public readonly details: ApiFieldIssue[] = [],
    public readonly retryAfterSeconds?: number
  ) {
    super(message);
  }
}

export interface PageResponse<T> {
  items: T[];
  meta: {
    page: number;
    page_size: number;
    total_items: number;
    total_pages: number;
  };
}

interface SessionTokens {
  accessToken: string;
  refreshToken: string;
}

// Armazene tokens conforme sua política de sessão (ex.: memória + sessionStorage).
let sessionTokens: SessionTokens | null = null;
let refreshInFlight: Promise<string | null> | null = null;

export function setSessionTokens(tokens: SessionTokens | null) {
  sessionTokens = tokens;
}

export function getAccessToken(): string | null {
  return sessionTokens?.accessToken ?? null;
}

async function refreshAccessTokenSingleFlight(): Promise<string | null> {
  if (!sessionTokens?.refreshToken) return null;
  if (refreshInFlight) return refreshInFlight;

  refreshInFlight = (async () => {
    try {
      const res = await fetch(`${API_BASE_URL}/api/v1/auth/refresh`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ refresh_token: sessionTokens!.refreshToken }),
      });
      if (!res.ok) {
        setSessionTokens(null);
        return null;
      }
      const data = await res.json();
      setSessionTokens({
        accessToken: data.access_token,
        refreshToken: data.refresh_token,
      });
      return data.access_token as string;
    } finally {
      refreshInFlight = null;
    }
  })();

  return refreshInFlight;
}

export async function apiFetch<T>(
  path: string,
  options: RequestInit & { auth?: "required" | "optional" | "none" } = {}
): Promise<T> {
  const { auth = "optional", headers, ...rest } = options;

  const buildHeaders = (token: string | null): HeadersInit => ({
    ...(rest.body ? { "Content-Type": "application/json" } : {}),
    ...(token && auth !== "none" ? { Authorization: `Bearer ${token}` } : {}),
    ...(headers ?? {}),
  });

  let response = await fetch(`${API_BASE_URL}${path}`, {
    ...rest,
    headers: buildHeaders(getAccessToken()),
  });

  // Tenta renovar 1 única vez se o access_token expirou (15 min)
  if (response.status === 401 && auth !== "none" && sessionTokens?.refreshToken) {
    const newAccessToken = await refreshAccessTokenSingleFlight();
    if (newAccessToken) {
      response = await fetch(`${API_BASE_URL}${path}`, {
        ...rest,
        headers: buildHeaders(newAccessToken),
      });
    }
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const contentType = response.headers.get("content-type") ?? "";
  const body = contentType.includes("application/json")
    ? await response.json()
    : null;

  if (!response.ok) {
    const err = (body as ApiErrorPayload | null)?.error;
    const retryAfterHeader = response.headers.get("Retry-After");
    throw new ApiError(
      response.status,
      err?.code ?? "HTTP_ERROR",
      err?.message ?? "Não foi possível concluir a requisição.",
      err?.request_id ?? "unknown",
      err?.details ?? [],
      retryAfterHeader ? Number(retryAfterHeader) : undefined
    );
  }

  return body as T;
}
```

---

## 3. Mapa de Integração por Página do Front-End

### 3.1. Autenticação, Cadastro de Estudante e LGPD Art. 14 (`/cadastro`, `/entrar`)

> [!WARNING]
> **Importante:** `POST /api/v1/users` é **exclusivo para `ADMIN`**. Para autocadastro público no front-end use sempre:
> - Estudantes: `POST /api/v1/auth/register`
> - Empresas parceiras: `POST /api/v1/partner-companies/register`

1. **Antes de abrir o formulário de cadastro:** chame `GET /api/v1/legal-documents/current` para obter o campo `version` vigente (ex.: `"2026-11"`). Envie essa mesma `version` em `terms_version` — versões obsoletas retornam `422 OUTDATED_TERMS_VERSION`.
2. **Proteção a menores (< 18 anos):** ao preencher `birth_date`, calcule a idade no front-end para exibir o checkbox explícito de consentimento dos pais/responsável (`guardian_consent: true`). O back-end sempre revalida a idade no fuso `America/Sao_Paulo`.
3. **Política de senha:** 8 a 72 caracteres (máx. 72 bytes UTF-8), contendo pelo menos 1 maiúscula, 1 minúscula, 1 número e 1 caractere especial.

| Ação | Método & Rota | Payload / Observação | Resposta |
| :--- | :--- | :--- | :--- |
| Cadastrar estudante | `POST /api/v1/auth/register` | `{ email, password, full_name, birth_date, city, neighborhood?, terms_accepted: true, terms_version, guardian_consent? }` | `201` `{ access_token, refresh_token, token_type, expires_in, user }` |
| Login (todos perfis) | `POST /api/v1/auth/login` | `{ email, password }` | `200` `{ access_token, refresh_token, token_type, expires_in, user }` |
| Renovar sessão | `POST /api/v1/auth/refresh` | `{ refresh_token }` | `200` novo par de tokens |
| Logout | `POST /api/v1/auth/logout` | `{ refresh_token }` + limpar estado local | `204 No Content` |
| Resumo da sessão | `GET /api/v1/auth/me` | Header `Bearer` | `200` `{ id, email, full_name, role, is_repo_collaborator, city }` |

---

### 3.2. Home e Páginas Institucionais (`/`, `/apoio`, `/faq`, `/privacidade`, `/contato`)

| Página | Método & Rota | Filtros / Payload | Autenticação |
| :--- | :--- | :--- | :--- |
| `/` (Métricas) | `GET /api/v1/impact-metrics` | — | Pública |
| `/` (Depoimentos) | `GET /api/v1/stories` | `?page=1&page_size=20` | Pública |
| `/` (Parceiros) | `GET /api/v1/partners` | `?page=1&page_size=20` | Pública |
| `/apoio` | `GET /api/v1/support-resources` | `?page=1&page_size=20` | Pública |
| `/faq` | `GET /api/v1/faqs` | `?category=participacao&page=1&page_size=20` | Pública |
| `/privacidade` / `/termos` | `GET /api/v1/legal-documents/current` | Retorna `version`, `title`, `minors_callout`, `sections[]` | Pública |
| `/contato` | `POST /api/v1/contact-messages` | `{ full_name, contact, subject: "duvida"\|"escola"\|"mentoria"\|"parceria", message, privacy_accepted: true }` | Pública (Rate Limit) |

---

### 3.3. Eventos e Inscrições (`/eventos`, `/eventos/:id`)

| Ação | Método & Rota | Query / Payload | Autenticação |
| :--- | :--- | :--- | :--- |
| Listar eventos públicos | `GET /api/v1/events` | `?category=&modality=&state_uf=&city=&starts_from=&starts_to=&page=1&page_size=20` | Pública |
| Detalhe do evento | `GET /api/v1/events/{event_id}` | Envie `Bearer` se logado (permite ao organizador ver seu `draft`) | Opcional |
| Inscrever-se | `POST /api/v1/events/{event_id}/registrations` | **Sem body** (`user_id` vem do JWT) | `STUDENT` ou `ADMIN` |
| Cancelar inscrição | `DELETE /api/v1/events/{event_id}/registrations/{registration_id}` | **Sem body** | Dono, organizador ou `ADMIN` |

**Valores de enums aceitos:**
- `category`: `ideathon`, `workshop`, `palestra`, `hackathon`, `mentoria`, `visita_tecnica`, `feira`, `outro`
- `modality`: `presencial`, `online`, `hibrido`

---

### 3.4. Empresas Parceiras e Oportunidades (`/empresas`, `/empresas/:slug`, `/oportunidades`)

| Ação | Método & Rota | Query / Payload | Autenticação |
| :--- | :--- | :--- | :--- |
| Cadastrar empresa | `POST /api/v1/partner-companies/register` | `{ company_name, cnpj, corporate_email, password, logo_url?, description, what_we_do, industry, city, state_uf, website_url?, linkedin_url?, instagram_url?, youtube_url?, terms_accepted: true, terms_version }` | Pública (Rate Limit) |
| Vitrine de empresas | `GET /api/v1/partner-companies` | `?industry=&state_uf=&city=&q=&page=1&page_size=20` | Pública (só `approved`, sem CNPJ/e-mail) |
| Perfil público da empresa | `GET /api/v1/partner-companies/{slug}` | — | Pública |
| Oportunidades da empresa | `GET /api/v1/partner-companies/{slug}/opportunities` | `?type=curso\|evento\|vaga_trabalho&page=1&page_size=20` | Pública |
| Vitrine de oportunidades | `GET /api/v1/opportunities` | `?type=&modality=&industry=&state_uf=&city=&company_slug=&page=1&page_size=20` | Pública |
| Detalhe da oportunidade | `GET /api/v1/opportunities/{opportunity_id}` | Envie `Bearer` se for dono/`ADMIN` para ver `draft` | Opcional |

> **UX de Moderação:** logo após `POST /api/v1/partner-companies/register`, `company.verification_status` vem como `"pending_review"`. Exiba um aviso claro no `/painel` informando que a empresa já pode editar seu perfil e criar rascunhos, mas só aparecerá na vitrine pública e poderá publicar oportunidades/eventos após aprovação da equipe CHAMA (`"approved"`).

---

### 3.5. Quizzes Interativos (`/quizzes`, `/quizzes/:slug`)

| Ação | Método & Rota | Payload / Comportamento | Autenticação |
| :--- | :--- | :--- | :--- |
| Listar quizzes | `GET /api/v1/quizzes` | `?page=1&page_size=20` | Pública |
| Abrir perguntas | `GET /api/v1/quizzes/{slug}` | Slugs padrão: `knowledge-v1`, `career-v1` (nunca contém gabarito) | Pública |
| Enviar respostas | `POST /api/v1/quizzes/{slug}/attempts` | `{ answers: [{ question_id, option_id }] }` (todas as perguntas obrigatórias) | Pública ou `Bearer` opcional (Rate Limit) |

- **Sem token:** avalia e devolve resultado imediato com `xp_awarded: 0` (modo anônimo LGPD).
- **Com token:** grava no histórico (`/api/v1/users/me/quiz-attempts`) e credita XP **uma única vez por quiz**.

---

### 3.6. Área do Usuário e Direitos LGPD (`/usuario`)

| Ação | Método & Rota | Payload / Observação | Autenticação |
| :--- | :--- | :--- | :--- |
| Meu perfil | `GET /api/v1/users/me` | Inclui `role`, `xp_total`, `is_repo_collaborator`, `github_username` | Obrigatória |
| Atualizar perfil | `PATCH /api/v1/users/me` | `{ full_name, bio?, city?, state_uf?, neighborhood?, avatar_url? }` | Obrigatória |
| Minhas inscrições | `GET /api/v1/users/me/registrations` | `?page=1&page_size=20` | Obrigatória |
| Meu histórico de quizzes | `GET /api/v1/users/me/quiz-attempts` | `?page=1&page_size=20` | Obrigatória |
| **Exportar meus dados (LGPD Art. 18, V)** | `GET /api/v1/users/me/export` | Baixe como `meus-dados-chama.json` via `Blob` | Obrigatória |
| **Excluir/anonimizar conta (LGPD Art. 18)** | `DELETE /api/v1/users/me` | Confirme com modal explícito; em `204`, limpe tokens e redirecione para `/` | Obrigatória |

---

### 3.7. Painel do Parceiro (`/painel` — `PARTNER` e `ADMIN`)

- **Minha empresa:** `GET /api/v1/partner-companies/me` (mostra `cnpj_masked`), `PATCH /api/v1/partner-companies/me`, `DELETE /api/v1/partner-companies/me`.
- **Meus eventos:** `GET /api/v1/events/managed`, `POST /api/v1/events`, `PATCH /api/v1/events/{id}` (só `draft`), `POST /api/v1/events/{id}/publish`, `POST /api/v1/events/{id}/cancel`.
- **Minhas oportunidades:** `GET /api/v1/opportunities/managed`, `POST /api/v1/opportunities` *(exclusivo `PARTNER`)*, `PATCH /api/v1/opportunities/{id}`, `POST /api/v1/opportunities/{id}/publish`, `POST /api/v1/opportunities/{id}/close`, `DELETE /api/v1/opportunities/{id}`.

---

### 3.8. Painel Administrativo (`/admin` — exclusivo `ADMIN`)

Exiba o menu `/admin` apenas quando `user.role === "admin"`:
- **Moderação de empresas:** `GET /api/v1/partner-companies/admin?status=pending_review`, `POST /api/v1/partner-companies/{id}/approve`, `POST /api/v1/partner-companies/{id}/suspend`.
- **Triagem de contato:** `GET /api/v1/contact-messages?status=new&subject=`, `PATCH /api/v1/contact-messages/{id}/status` (`new|in_review|resolved|archived`).
- **Gestão de usuários:** `GET /api/v1/users?role=`, `POST /api/v1/users` (cria `student`/`partner` institucional).
- **Gestão de conteúdo:** `POST`/`DELETE` em `/api/v1/stories`, `/api/v1/partners`, `/api/v1/support-resources`, `/api/v1/faqs`.
- **Colaboradores oficiais do repositório (V9):** `GET /api/v1/admin/collaborators`, `POST /api/v1/admin/collaborators/activate` (onboarding inicial com `bootstrap_token`), `POST /api/v1/admin/collaborators/{github_username}/link-user` (aceita `{ "user_id" }` ou `{ "email" }`).

---

## 4. Tabela de Tratamento de Erros (`error.code`) na UI

| HTTP | `error.code` | Ação Recomendada no Front-End |
| :--- | :--- | :--- |
| `400` | `MALFORMED_REQUEST` / `INVALID_PARAMETER` | Erro de contrato/payload do front-end — verificar campos extras ou UUID inválido. |
| `401` | `UNAUTHORIZED` / `INVALID_TOKEN` | Tentar refresh único; se falhar, limpar sessão e redirecionar para `/entrar`. |
| `401` | `INVALID_CREDENTIALS` | Exibir mensagem genérica no formulário de login: *"E-mail ou senha inválidos."* |
| `403` | `COMPANY_NOT_APPROVED` | Exibir banner no `/painel`: *"Sua empresa ainda aguarda aprovação da equipe CHAMA para publicar."* |
| `403` | `FORBIDDEN` | Exibir tela de acesso restrito (usuário sem papel necessário). |
| `404` | `*_NOT_FOUND` | Recurso inexistente, rascunho privado ou sem permissão (BOLA/IDOR) — exibir estado 404 amigável. |
| `409` | `EMAIL_ALREADY_EXISTS` / `CNPJ_ALREADY_EXISTS` | Destacar campo correspondente sugerindo login ou recuperação de acesso. |
| `409` | `ALREADY_REGISTERED` / `EVENT_FULL` | Atualizar estado do botão de inscrição para *"Já inscrito"* ou *"Vagas esgotadas"*. |
| `422` | `GUARDIAN_CONSENT_REQUIRED` | Destacar checkbox obrigatório do responsável legal (LGPD Art. 14). |
| `422` | `OUTDATED_TERMS_VERSION` | Recarregar `GET /api/v1/legal-documents/current` e pedir novo aceite dos termos atualizados. |
| `422` | `VALIDATION_ERROR` | Mapear `error.details[]` (`{ field, issue }`) diretamente nos inputs do formulário. |
| `429` | `RATE_LIMIT_EXCEEDED` | Desabilitar botão de envio com contagem regressiva baseada no header `Retry-After`. |

---

## 5. Checklist Rápido para Rodar Back-End + Front-End Localmente

1. **Subir o Back-End:**
   ```bash
   docker compose up --build -d
   # ou localmente com perfil dev:
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
   ```
2. **Confirmar saúde da API:**
   ```bash
   curl http://localhost:8080/health/ready
   # Esperado: {"status":"UP","database":"UP",...}
   ```
3. **Apontar o Front-End** para `http://localhost:8080` (rodando em `http://localhost:3000` ou `http://localhost:5173`, já autorizados no CORS do perfil `dev`).
4. **Testar o fluxo completo:** carregar `/` (`impact-metrics` + `stories` + `partners`) → carregar `GET /api/v1/legal-documents/current` → cadastrar estudante em `POST /api/v1/auth/register` → acessar `/usuario` (`GET /api/v1/users/me` e `/export`) → responder quiz `knowledge-v1` → inscrever-se em evento publicado.

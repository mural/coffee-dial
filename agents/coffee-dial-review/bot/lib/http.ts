const USER_AGENT = "coffee-dial-review";
const TIMEOUT_MS = 15_000;
const BODY_LIMIT = 800;

export type HttpProbe = {
  url: string;
  ok: boolean;
  status: number | null;
  contentType: string | null;
  bodySnippet: string | null;
  error: string | null;
};

export async function probe(
  url: string,
  init: RequestInit = {},
): Promise<HttpProbe> {
  try {
    const response = await fetch(url, {
      ...init,
      redirect: "follow",
      signal: AbortSignal.timeout(TIMEOUT_MS),
      headers: {
        "user-agent": USER_AGENT,
        accept: "*/*",
        ...(init.headers ?? {}),
      },
    });
    const contentType = response.headers.get("content-type");
    const text = await response.text();
    return {
      url,
      ok: response.ok,
      status: response.status,
      contentType,
      bodySnippet: text.slice(0, BODY_LIMIT),
      error: null,
    };
  } catch (error) {
    return {
      url,
      ok: false,
      status: null,
      contentType: null,
      bodySnippet: null,
      error: error instanceof Error ? error.message : String(error),
    };
  }
}

export async function githubJson(path: string): Promise<{
  ok: boolean;
  status: number | null;
  data: unknown;
  error: string | null;
}> {
  const url = path.startsWith("https://")
    ? path
    : `https://api.github.com${path}`;
  try {
    const response = await fetch(url, {
      signal: AbortSignal.timeout(TIMEOUT_MS),
      headers: {
        "user-agent": USER_AGENT,
        accept: "application/vnd.github+json",
      },
    });
    const text = await response.text();
    let data: unknown = null;
    try {
      data = text ? JSON.parse(text) : null;
    } catch {
      data = { raw: text.slice(0, BODY_LIMIT) };
    }
    return {
      ok: response.ok,
      status: response.status,
      data,
      error: response.ok ? null : `GitHub HTTP ${response.status} for ${path}`,
    };
  } catch (error) {
    return {
      ok: false,
      status: null,
      data: null,
      error: error instanceof Error ? error.message : String(error),
    };
  }
}

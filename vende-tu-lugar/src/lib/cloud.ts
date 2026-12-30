type CloudflareEnv = {
  DB?: D1DatabaseLike;
  PUBLIC_GUESTS?: string;
};

export type D1DatabaseLike = {
  prepare: (query: string) => {
    bind: (...params: unknown[]) => {
      all: <T>() => Promise<{ results?: T[] }>;
      run: () => Promise<unknown>;
    };
    all: <T>() => Promise<{ results?: T[] }>;
    run: () => Promise<unknown>;
  };
  exec: (query: string) => Promise<unknown>;
};

export async function cloudflareEnv(): Promise<CloudflareEnv | null> {
  try {
    const mod = (await import("cloudflare:workers")) as { env?: CloudflareEnv };
    return mod.env ?? null;
  } catch {
    return null;
  }
}

export async function guestsEnabled(): Promise<boolean> {
  if (process.env.PUBLIC_GUESTS === "1") return true;
  const env = await cloudflareEnv();
  return env?.PUBLIC_GUESTS === "1" || Boolean(env?.DB);
}

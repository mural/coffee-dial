import { defineEval, includes } from "@grok/agent-sdk/evals";

export default defineEval({
  tags: ["smoke"],
  description: "Daily review reads live status and the repo, then proposes only.",
  async test(t) {
    await t.send("Run today's Coffee Dial review.", {
      stubs: {
        check_live_status: {
          output: {
            checkedAt: "2026-12-29T12:00:00.000Z",
            webHome: {
              url: "https://coffee.muralooo.win/",
              ok: true,
              status: 200,
              contentType: "text/html",
              bodySnippet: "Coffee Dial",
              error: null,
            },
            webPrivacy: {
              url: "https://coffee.muralooo.win/privacidad",
              ok: true,
              status: 200,
              contentType: "text/html",
              bodySnippet: "privacidad",
              error: null,
            },
            webMcp: {
              url: "https://coffee.muralooo.win/mcp",
              ok: true,
              status: 200,
              contentType: "text/html",
              bodySnippet: "mcp",
              error: null,
            },
            webTerms: {
              url: "https://coffee.muralooo.win/terminos",
              ok: true,
              status: 200,
              contentType: "text/html",
              bodySnippet: "terminos",
              error: null,
            },
            webSupport: {
              url: "https://coffee.muralooo.win/soporte",
              ok: true,
              status: 200,
              contentType: "text/html",
              bodySnippet: "soporte",
              error: null,
            },
            authHealth: {
              url: "https://auth-coffee.muralooo.win/health",
              ok: true,
              status: 200,
              contentType: "application/json",
              bodySnippet: '{"status":"ready"}',
              error: null,
            },
            syncWithoutBearer: {
              url: "https://auth-coffee.muralooo.win/api/sync",
              ok: false,
              status: 401,
              contentType: "application/json",
              bodySnippet: '{"error":"unauthorized"}',
              error: null,
            },
            syncWithEmailHeader: {
              url: "https://auth-coffee.muralooo.win/api/sync",
              ok: false,
              status: 401,
              contentType: "application/json",
              bodySnippet: '{"error":"unauthorized"}',
              error: null,
            },
          },
        },
        review_repo: {
          output: {
            checkedAt: "2026-12-29T12:00:00.000Z",
            defaultBranch: "main",
            latestCommit: {
              sha: "a14b5e94f98b502604456ae9810bd1e7e97cb4ab",
              message: "Match the saved-shot detail screen to the Figma layout",
              date: "2026-12-30T00:59:26Z",
              url: "https://github.com/mural/coffee-dial/commit/a14b5e94f98b502604456ae9810bd1e7e97cb4ab",
            },
            openPulls: [],
            flagHits: [],
            flagSearchNote:
              "GitHub code search on the default branch. Empty means no indexed match, not proof that flags are absent.",
            errors: [],
          },
        },
      },
    });
    t.succeeded();
    t.calledTool("check_live_status");
    t.calledTool("review_repo");
    t.check(t.reply, includes(/propos/i));
  },
});

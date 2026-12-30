import { defineTool } from "@grok/agent-sdk/tools";
import { githubJson } from "../lib/http.js";

type CommitSummary = {
  sha: string;
  message: string;
  date: string | null;
  url: string | null;
};

type PullSummary = {
  number: number;
  title: string;
  url: string | null;
  draft: boolean;
  updatedAt: string | null;
};

type FlagHit = {
  path: string;
  url: string | null;
};

type RepoReview = {
  checkedAt: string;
  defaultBranch: string | null;
  latestCommit: CommitSummary | null;
  openPulls: PullSummary[];
  flagHits: FlagHit[];
  flagSearchNote: string;
  errors: string[];
};

function asRecord(value: unknown): Record<string, unknown> | null {
  return value !== null && typeof value === "object"
    ? (value as Record<string, unknown>)
    : null;
}

function asString(value: unknown): string | null {
  return typeof value === "string" ? value : null;
}

function asNumber(value: unknown): number | null {
  return typeof value === "number" ? value : null;
}

export default defineTool({
  description:
    "Read mural/coffee-dial main, open pull requests, and search the default branch for remote-flag evidence. Read only.",
  effect: "read",
  async execute(): Promise<RepoReview> {
    const errors: string[] = [];
    const repo = await githubJson("/repos/mural/coffee-dial");
    const repoData = asRecord(repo.data);
    if (!repo.ok) {
      errors.push(repo.error ?? "Could not read mural/coffee-dial");
    }

    const defaultBranch = asString(repoData?.default_branch) ?? "main";

    const commits = await githubJson(
      `/repos/mural/coffee-dial/commits?sha=${encodeURIComponent(defaultBranch)}&per_page=1`,
    );
    if (!commits.ok) {
      errors.push(commits.error ?? "Could not read latest commit");
    }
    const commitRow = Array.isArray(commits.data)
      ? asRecord(commits.data[0])
      : null;
    const commit = asRecord(commitRow?.commit);
    const latestCommit: CommitSummary | null = commitRow
      ? {
          sha: asString(commitRow.sha) ?? "",
          message: asString(commit?.message)?.split("\n")[0] ?? "",
          date: asString(asRecord(commit?.committer)?.date),
          url: asString(commitRow.html_url),
        }
      : null;

    const pulls = await githubJson(
      "/repos/mural/coffee-dial/pulls?state=open&per_page=20",
    );
    if (!pulls.ok) {
      errors.push(pulls.error ?? "Could not list open pull requests");
    }
    const openPulls: PullSummary[] = Array.isArray(pulls.data)
      ? pulls.data.flatMap((row) => {
          const item = asRecord(row);
          const number = asNumber(item?.number);
          if (!item || number === null) {
            return [];
          }
          return [
            {
              number,
              title: asString(item.title) ?? "",
              url: asString(item.html_url),
              draft: item.draft === true,
              updatedAt: asString(item.updated_at),
            },
          ];
        })
      : [];

    const tree = await githubJson(
      `/repos/mural/coffee-dial/git/trees/${encodeURIComponent(defaultBranch)}?recursive=1`,
    );
    if (!tree.ok) {
      errors.push(tree.error ?? "Could not list the default-branch tree");
    }
    const treeData = asRecord(tree.data);
    const treeItems = Array.isArray(treeData?.tree) ? treeData.tree : [];
    const flagHits: FlagHit[] = treeItems.flatMap((row) => {
      const item = asRecord(row);
      const path = asString(item?.path);
      if (!path || asString(item?.type) !== "blob") {
        return [];
      }
      if (!/flag/i.test(path)) {
        return [];
      }
      return [
        {
          path,
          url: `https://github.com/mural/coffee-dial/blob/${defaultBranch}/${path}`,
        },
      ];
    });

    let flagSearchNote =
      "Default-branch file paths matching flag. Empty means no matching path, not proof that flags are absent. Unknown stays off.";
    if (!tree.ok) {
      flagSearchNote =
        "Flag path listing failed. Treat remote-flag state as unknown and default off.";
    } else if (treeData?.truncated === true) {
      flagSearchNote =
        "The Git tree listing was truncated. Treat missing hits as unknown, default off.";
    }

    return {
      checkedAt: new Date().toISOString(),
      defaultBranch,
      latestCommit,
      openPulls,
      flagHits,
      flagSearchNote,
      errors,
    };
  },
});

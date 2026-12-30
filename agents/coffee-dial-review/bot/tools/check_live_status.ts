import { defineTool } from "@grok/agent-sdk/tools";
import { probe, type HttpProbe } from "../lib/http.js";

type LiveStatus = {
  checkedAt: string;
  webHome: HttpProbe;
  webPrivacy: HttpProbe;
  webMcp: HttpProbe;
  webTerms: HttpProbe;
  webSupport: HttpProbe;
  authHealth: HttpProbe;
  syncWithoutBearer: HttpProbe;
  syncWithEmailHeader: HttpProbe;
};

export default defineTool({
  description:
    "Read public Coffee Dial web and auth endpoints. Does not sign in or write.",
  effect: "read",
  async execute(): Promise<LiveStatus> {
    const [
      webHome,
      webPrivacy,
      webMcp,
      webTerms,
      webSupport,
      authHealth,
      syncWithoutBearer,
      syncWithEmailHeader,
    ] = await Promise.all([
      probe("https://coffee.muralooo.win/"),
      probe("https://coffee.muralooo.win/privacidad"),
      probe("https://coffee.muralooo.win/mcp"),
      probe("https://coffee.muralooo.win/terminos"),
      probe("https://coffee.muralooo.win/soporte"),
      probe("https://auth-coffee.muralooo.win/health"),
      probe("https://auth-coffee.muralooo.win/api/sync"),
      probe("https://auth-coffee.muralooo.win/api/sync", {
        headers: { "X-User-Email": "review@example.invalid" },
      }),
    ]);

    return {
      checkedAt: new Date().toISOString(),
      webHome,
      webPrivacy,
      webMcp,
      webTerms,
      webSupport,
      authHealth,
      syncWithoutBearer,
      syncWithEmailHeader,
    };
  },
});

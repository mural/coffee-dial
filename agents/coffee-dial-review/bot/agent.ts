import { defineAgent } from "@grok/agent-sdk";

export default defineAgent({
  name: "coffee-dial-review",
  description:
    "Daily read-only review of Coffee Dial. Proposes checks and improvements. Does not merge, deploy, publish, or turn flags on.",
  model: {
    id: "grok-4.7",
    params: [
      { id: "reasoning_effort", value: "high" },
      { id: "fast", value: "true" },
    ],
  },
  tools: ["read", "grep", "glob", "ls"],
  hosting: {
    egressDomains: [
      "coffee.muralooo.win",
      "auth-coffee.muralooo.win",
      "api.github.com",
      "github.com",
    ],
  },
});

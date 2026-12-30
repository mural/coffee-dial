import { bindings, defineConfig, defineWorker } from "cf/config";

export default defineConfig({
  worker: defineWorker({
    name: "vende-tu-lugar",
    entrypoint: "vinext/server/fetch-handler",
    compatibilityDate: "2026-12-15",
    assets: {
      htmlHandling: "none",
      notFoundHandling: "none",
      runWorkerFirst: ["/*", "!/_next/static/*", "!/*/_next/static/*"],
    },
    env: {
      ASSETS: bindings.assets(),
      DB: bindings.d1({ name: "vende-tu-lugar" }),
      PUBLIC_GUESTS: bindings.text("1"),
    },
  }),
});

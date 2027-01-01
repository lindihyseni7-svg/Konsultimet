import { defineConfig } from "@playwright/test";

export default defineConfig({ testDir: "e2e", timeout: 40_000, use: { baseURL: "http://localhost:5201" }, webServer: { command: "java -jar ../target/konsultimet.jar", port: 5201, env: { PORT: "5201" } } });

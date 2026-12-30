import http from "node:http";
import { createApp } from "./index.ts";

const port = Number.parseInt(process.env.PORT ?? "8787", 10);
const host = process.env.HOST ?? "0.0.0.0";
const app = createApp({
  githubToken: process.env.GITHUB_TOKEN,
});

const server = http.createServer(async (req, res) => {
  const originHost = req.headers.host ?? `127.0.0.1:${port}`;
  const requestUrl = `http://${originHost}${req.url ?? "/"}`;
  const headers = new Headers();
  for (const [key, value] of Object.entries(req.headers)) {
    if (Array.isArray(value)) {
      for (const item of value) {
        headers.append(key, item);
      }
    } else if (typeof value === "string") {
      headers.set(key, value);
    }
  }

  const webRequest = new Request(requestUrl, {
    method: req.method ?? "GET",
    headers,
  });

  const webResponse = await app.fetch(webRequest);
  res.statusCode = webResponse.status;
  webResponse.headers.forEach((value, key) => {
    res.setHeader(key, value);
  });

  if (webResponse.body) {
    const buffer = Buffer.from(await webResponse.arrayBuffer());
    res.end(buffer);
  } else {
    res.end();
  }
});

server.listen(port, host, () => {
  console.log(
    JSON.stringify({
      message: "gitstore local server started",
      url: `http://127.0.0.1:${port}`,
      rateLimitConfigured: Boolean(process.env.GITHUB_TOKEN?.trim()),
    })
  );
});

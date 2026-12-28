// Illustrative create/read mix. This is not a throughput claim.
// Run only against the local loopback service.
// Record p95/p99 only from a real k6 summary. Do not paste invented numbers.
//
//   k6 run -e BASE_URL=http://127.0.0.1:8080 \
//     -e USER=owner-a -e PASS=replace-local-owner-a \
//     case-studies/url-shortener/perf/k6-create-read.js

import http from "k6/http";
import { check } from "k6";
import encoding from "k6/encoding";

export const options = {
  vus: 2,
  duration: "15s",
  thresholds: {},
};

const base = __ENV.BASE_URL || "http://127.0.0.1:8080";
const user = __ENV.USER || "owner-a";
const pass = __ENV.PASS || "replace-local-owner-a";
const auth = "Basic " + encoding.b64encode(`${user}:${pass}`);

export default function () {
  const alias = `k6${__VU}${__ITER}`.slice(0, 32);
  const created = http.post(
    `${base}/api/v1/links`,
    JSON.stringify({ destination: "https://example.com/k6", alias }),
    { headers: { Authorization: auth, "Content-Type": "application/json" } },
  );
  check(created, { "create is 201 or 409": (r) => r.status === 201 || r.status === 409 });

  const first = http.get(`${base}/r/${alias}`, { redirects: 0 });
  const second = http.get(`${base}/r/${alias}`, { redirects: 0 });
  check(first, {
    "first redirect is 302": (r) => r.status === 302,
    "first source is labeled": (r) => r.headers["X-Redirect-Source"] === "database" || r.headers["X-Redirect-Source"] === "cache",
  });
  check(second, {
    "second redirect is 302": (r) => r.status === 302,
    "second source is labeled": (r) => r.headers["X-Redirect-Source"] === "database" || r.headers["X-Redirect-Source"] === "cache",
  });
}

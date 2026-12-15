const REPO = "JuggyBob/CalculatorSuiteAndroid";
let tag = "";
let apkUrl = `https://github.com/${REPO}/releases/latest`;
let apkDigest = "";
try {
  const res = await fetch(`https://api.github.com/repos/${REPO}/releases/latest`, {
    headers: { Accept: "application/vnd.github+json", ...(process.env.GITHUB_TOKEN ? { Authorization: `Bearer ${process.env.GITHUB_TOKEN}` } : {}) },
    signal: AbortSignal.timeout(8000),
  });
  if (res.ok) {
    const rel = await res.json();
    tag = rel.tag_name ?? "";
    const asset = (rel.assets ?? []).find((a) => a.name?.toLowerCase().endsWith(".apk"));
    if (asset) {
      apkUrl = asset.browser_download_url;
      apkDigest = (asset.digest ?? "").replace(/^sha256:/, "");
    }
  }
} catch {}
export const releaseTag = tag;
export const releaseVersion = tag.replace(/^v/, "");
export const releaseApk = apkUrl;
export const releaseUrl = tag ? `https://github.com/${REPO}/releases/tag/${tag}` : `https://github.com/${REPO}/releases/latest`;
export const apkName = apkUrl.split("/").pop() ?? "";
export const apkSha256 = apkDigest;

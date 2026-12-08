(function () {
  function detectRepository() {
    // 1. Auto-injected by .github/workflows/pages-deploy.yml (works for custom domains too)
    const cfg = window.__MY_RESUME_CONFIG__ || window.__RESUMECRAFT_CONFIG__ || {};
    if (cfg.owner && cfg.repo) {
      return { owner: String(cfg.owner).trim(), repo: String(cfg.repo).trim() };
    }

    // 2. Zero-config auto-detection when hosted on GitHub Pages (https://<owner>.github.io/<repo>/)
    const host = (window.location.hostname || "").toLowerCase();
    if (host.endsWith(".github.io")) {
      const owner = host.slice(0, -".github.io".length);
      const pathParts = (window.location.pathname || "/")
        .split("/")
        .filter(Boolean);
      const repo = pathParts.length > 0 ? pathParts[0] : `${owner}.github.io`;
      if (owner && repo) {
        return { owner, repo };
      }
    }

    // 3. Fallback default
    return { owner: "my-resume", repo: "my-resume-android" };
  }

  const { owner: GITHUB_OWNER, repo: GITHUB_REPO } = detectRepository();
  const REPO_URL = `https://github.com/${GITHUB_OWNER}/${GITHUB_REPO}`;
  const FALLBACK_RELEASES_URL = `${REPO_URL}/releases`;

  const yearEl = document.getElementById("year");
  if (yearEl) {
    yearEl.textContent = String(new Date().getFullYear());
  }

  // Immediately wire repository links dynamically before API fetch completes
  const issuesLink = document.getElementById("github-issues-link");
  if (issuesLink) issuesLink.href = `${REPO_URL}/issues`;

  const downloadLink = document.getElementById("apk-download-link");
  const heroBtn = document.getElementById("hero-download-btn");
  const notesLink = document.getElementById("release-notes-link");
  const heroNotes = document.getElementById("hero-notes-link");

  if (downloadLink) downloadLink.href = `${FALLBACK_RELEASES_URL}/latest`;
  if (notesLink) notesLink.href = FALLBACK_RELEASES_URL;
  if (heroNotes) heroNotes.href = FALLBACK_RELEASES_URL;

  async function loadLatestRelease() {
    const badge = document.getElementById("latest-version-badge");
    const tagEl = document.getElementById("release-tag");
    const statusEl = document.getElementById("release-status");

    try {
      const response = await fetch(
        `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}/releases/latest`,
        { headers: { Accept: "application/vnd.github+json" } }
      );
      if (!response.ok) {
        throw new Error(`HTTP ${response.status}`);
      }
      const data = await response.json();
      const tag = data.tag_name || "v1.0.0";
      const htmlUrl = data.html_url || FALLBACK_RELEASES_URL;
      const apkAsset = Array.isArray(data.assets)
        ? data.assets.find(
            (a) =>
              a.name &&
              a.name.toLowerCase().startsWith("myresume") &&
              a.name.toLowerCase().endsWith(".apk")
          ) ||
          data.assets.find((a) => a.name && a.name.toLowerCase().endsWith(".apk"))
        : null;

      if (badge) badge.textContent = tag;
      if (tagEl) tagEl.textContent = tag;
      if (notesLink) notesLink.href = htmlUrl;
      if (heroNotes) heroNotes.href = htmlUrl;

      if (apkAsset && apkAsset.browser_download_url) {
        if (downloadLink) downloadLink.href = apkAsset.browser_download_url;
        if (heroBtn) heroBtn.href = apkAsset.browser_download_url;
        if (statusEl) statusEl.textContent = ` (${apkAsset.name} • ${GITHUB_OWNER}/${GITHUB_REPO})`;
      } else {
        if (downloadLink) downloadLink.href = htmlUrl;
        if (statusEl) statusEl.textContent = ` (${GITHUB_OWNER}/${GITHUB_REPO})`;
      }
    } catch (_err) {
      if (statusEl) {
        statusEl.textContent = ` (Linked to ${GITHUB_OWNER}/${GITHUB_REPO} — publish a vX.Y.Z release to populate live APK links)`;
      }
    }
  }

  loadLatestRelease();
})();

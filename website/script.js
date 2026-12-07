(function () {
  // Configurable public GitHub repository for APK releases (no credentials required)
  const GITHUB_OWNER = "resumecraft-ai";
  const GITHUB_REPO = "resumecraft-android";
  const FALLBACK_RELEASES_URL = `https://github.com/${GITHUB_OWNER}/${GITHUB_REPO}/releases`;

  const yearEl = document.getElementById("year");
  if (yearEl) {
    yearEl.textContent = String(new Date().getFullYear());
  }

  async function loadLatestRelease() {
    const badge = document.getElementById("latest-version-badge");
    const tagEl = document.getElementById("release-tag");
    const statusEl = document.getElementById("release-status");
    const downloadLink = document.getElementById("apk-download-link");
    const heroBtn = document.getElementById("hero-download-btn");
    const notesLink = document.getElementById("release-notes-link");
    const heroNotes = document.getElementById("hero-notes-link");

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
        ? data.assets.find((a) => a.name && a.name.toLowerCase().endsWith(".apk"))
        : null;

      if (badge) badge.textContent = tag;
      if (tagEl) tagEl.textContent = tag;
      if (notesLink) notesLink.href = htmlUrl;
      if (heroNotes) heroNotes.href = htmlUrl;

      if (apkAsset && apkAsset.browser_download_url) {
        if (downloadLink) downloadLink.href = apkAsset.browser_download_url;
        if (heroBtn) heroBtn.href = apkAsset.browser_download_url;
        if (statusEl) statusEl.textContent = ` (${apkAsset.name})`;
      } else {
        if (downloadLink) downloadLink.href = htmlUrl;
        if (statusEl) statusEl.textContent = " (See GitHub Releases for APK asset)";
      }
    } catch (_err) {
      if (statusEl) {
        statusEl.textContent = " (Connect your repository releases to populate live APK links)";
      }
    }
  }

  loadLatestRelease();
})();

/* ==========================================================================
   MORGAN — Static Showcase Interactivity & Live latest.json Hydration
   Zero dependencies, zero build step, safe DOM textContent rendering.
   ========================================================================== */

(() => {
  'use strict';

  const FALLBACK_RELEASES_URL = 'https://github.com/viratkohlifromdelhi-web/MORGAN/releases/latest';
  const REDUCED_MOTION = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  function isSafeHttpsUrl(value) {
    return typeof value === 'string' && /^https:\/\/[^\s]+$/i.test(value.trim());
  }

  function formatReleaseDate(raw) {
    if (!raw || typeof raw !== 'string') return 'Latest GitHub Build';
    const d = new Date(raw);
    if (Number.isNaN(d.getTime())) return raw;
    return d.toLocaleDateString(undefined, {
      year: 'numeric',
      month: 'short',
      day: 'numeric',
    });
  }

  function formatBytes(val, unitLabel = 'Signed APK', fallback = 'Direct Signed APK') {
    if (typeof val === 'string' && val.trim()) return val.trim();
    const num = Number(val);
    if (!Number.isFinite(num) || num <= 0) return fallback;
    const mb = num / (1024 * 1024);
    return `${mb.toFixed(1)} MB · ${unitLabel}`;
  }

  function setAllText(selector, text) {
    document.querySelectorAll(selector).forEach((el) => {
      el.textContent = text;
    });
  }

  function formatTimestampFull(raw) {
    if (!raw || typeof raw !== 'string') return 'Latest GitHub Build';
    const d = new Date(raw);
    if (Number.isNaN(d.getTime())) return raw;
    return d.toLocaleString(undefined, {
      day: '2-digit',
      month: 'short',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
    });
  }

  function sanitizeFileName(raw, versionName, buildCode) {
    const cleaned = typeof raw === 'string' ? raw.trim() : '';
    if (cleaned && /^[A-Za-z0-9._-]+\.apk$/i.test(cleaned)) {
      return cleaned;
    }
    const cleanVer = String(versionName || '').trim().replace(/^v/i, '');
    if (cleanVer && buildCode) {
      return `Morgan-v${cleanVer}-b${buildCode}.apk`;
    }
    if (cleanVer) {
      return `Morgan-v${cleanVer}.apk`;
    }
    return 'Morgan-latest.apk';
  }

  function createDownloadSvg() {
    const ns = 'http://www.w3.org/2000/svg';
    const svg = document.createElementNS(ns, 'svg');
    svg.setAttribute('width', '15');
    svg.setAttribute('height', '15');
    svg.setAttribute('viewBox', '0 0 24 24');
    svg.setAttribute('fill', 'none');
    svg.setAttribute('stroke', 'currentColor');
    svg.setAttribute('stroke-width', '2.8');
    svg.setAttribute('stroke-linecap', 'round');
    svg.setAttribute('stroke-linejoin', 'round');
    svg.setAttribute('aria-hidden', 'true');

    ['M12 3v12', 'm7 10 5 5 5-5', 'M5 20h14'].forEach((d) => {
      const p = document.createElementNS(ns, 'path');
      p.setAttribute('d', d);
      svg.appendChild(p);
    });
    return svg;
  }

  function buildTimelineSummary(summaryRaw) {
    const wrap = document.createElement('div');
    wrap.className = 'timeline-summary';

    const lines = String(summaryRaw || 'Signed Android release build.')
      .replace(/\r\n/g, '\n')
      .split('\n')
      .map((line) => line.trim())
      .filter(Boolean);

    if (!lines.length) {
      const p = document.createElement('p');
      p.className = 'timeline-summary-lead';
      p.textContent = 'Signed Android release build.';
      wrap.appendChild(p);
      return wrap;
    }

    const lead = document.createElement('p');
    lead.className = 'timeline-summary-lead';
    lead.textContent = lines[0].replace(/^[-*•]\s*/, '');
    wrap.appendChild(lead);

    if (lines.length > 1) {
      const ul = document.createElement('ul');
      ul.className = 'timeline-summary-notes';
      lines.slice(1).forEach((line) => {
        const li = document.createElement('li');
        li.textContent = line.replace(/^[-*•]\s*/, '');
        ul.appendChild(li);
      });
      wrap.appendChild(ul);
    }

    return wrap;
  }

  function renderUpgradeTimeline(data) {
    const listEl = document.getElementById('upgrade-timeline-list');
    const countEl = document.getElementById('timeline-count');
    if (!listEl) return;

    const rawHistory = Array.isArray(data && data.history) ? data.history : [];
    const entries = rawHistory.length > 0
      ? rawHistory
      : [
          {
            versionName: data.versionName || data.version || '',
            versionCode: data.versionCode ?? data.build ?? '',
            fileName: data.fileName || '',
            downloadUrl: data.downloadUrl || data.apkUrl || '',
            timestampIso: data.publishedAt || data.updatedAt || '',
            timestampIst: data.publishedAtIst || '',
            summary: data.releaseNotes || data.notes || '',
          },
        ];

    listEl.textContent = '';

    entries.forEach((entry, idx) => {
      const isLatest = idx === 0;
      const rawVer = String(entry.versionName || '').trim().replace(/^v/i, '');
      const verLabel = rawVer ? `v${rawVer}` : 'Latest';
      const buildNum = entry.versionCode ?? '';
      const versionText = buildNum ? `${verLabel} (Build ${buildNum})` : verLabel;
      const entryFileName = sanitizeFileName(entry.fileName, rawVer, buildNum);
      const urlCandidate = entry.downloadUrl || entry.apkUrl || '';
      const hasDirectApk = isSafeHttpsUrl(urlCandidate);
      const safeHref = hasDirectApk ? urlCandidate.trim() : FALLBACK_RELEASES_URL;
      const timeText =
        (typeof entry.timestampIst === 'string' && entry.timestampIst.trim()) ||
        formatTimestampFull(entry.timestampIso || '');

      const li = document.createElement('li');
      li.className = isLatest ? 'timeline-item is-latest' : 'timeline-item';

      const node = document.createElement('span');
      node.className = 'timeline-node';
      node.setAttribute('aria-hidden', 'true');

      const card = document.createElement('article');
      card.className = 'timeline-card';

      const head = document.createElement('div');
      head.className = 'timeline-card-head';

      const badges = document.createElement('div');
      badges.className = 'timeline-badges';

      const statusBadge = document.createElement('span');
      if (isLatest) {
        statusBadge.className = 'timeline-badge-latest';
        statusBadge.textContent = '● LATEST';
      } else {
        statusBadge.className = 'timeline-badge-archive';
        statusBadge.textContent = buildNum ? `BUILD #${buildNum}` : `RELEASE #${entries.length - idx}`;
      }

      const verPill = document.createElement('span');
      verPill.className = 'timeline-version-pill';
      verPill.textContent = versionText;

      badges.append(statusBadge, verPill);

      const timeEl = document.createElement('time');
      timeEl.className = 'timeline-timestamp';
      if (typeof entry.timestampIso === 'string' && entry.timestampIso.trim()) {
        timeEl.setAttribute('datetime', entry.timestampIso.trim());
      }
      timeEl.textContent = timeText;

      head.append(badges, timeEl);

      const summaryEl = buildTimelineSummary(entry.summary || entry.releaseNotes);

      const foot = document.createElement('div');
      foot.className = 'timeline-card-foot';

      const dlLink = document.createElement('a');
      dlLink.className = 'timeline-download-btn';
      dlLink.setAttribute('href', safeHref);
      if (hasDirectApk) {
        dlLink.setAttribute('download', entryFileName);
      } else {
        dlLink.setAttribute('target', '_blank');
        dlLink.setAttribute('rel', 'noopener noreferrer');
      }
      dlLink.append(createDownloadSvg(), document.createTextNode(`Download ${entryFileName}`));

      const footTag = document.createElement('span');
      footTag.className = 'timeline-foot-tag';
      footTag.textContent = isLatest ? 'ACTIVE LIVE BUILD · SIGNED APK' : 'ARCHIVED SIGNED APK';

      foot.append(dlLink, footTag);
      card.append(head, summaryEl, foot);
      li.append(node, card);
      listEl.appendChild(li);
    });

    if (countEl) {
      const n = entries.length;
      countEl.textContent = n === 1 ? '1 Release Logged' : `${n} Releases Logged`;
    }
  }

  function renderTimelineFallback() {
    const listEl = document.getElementById('upgrade-timeline-list');
    const countEl = document.getElementById('timeline-count');
    if (countEl) countEl.textContent = 'Live feed offline';
    if (!listEl) return;

    listEl.textContent = '';
    const li = document.createElement('li');
    li.className = 'timeline-item is-latest';

    const node = document.createElement('span');
    node.className = 'timeline-node';
    node.setAttribute('aria-hidden', 'true');

    const card = document.createElement('article');
    card.className = 'timeline-card';

    const summaryEl = buildTimelineSummary(
      'Unable to fetch latest.json right now.\nAll signed Morgan builds remain available on GitHub Releases.'
    );

    const foot = document.createElement('div');
    foot.className = 'timeline-card-foot';

    const link = document.createElement('a');
    link.className = 'timeline-download-btn';
    link.setAttribute('href', FALLBACK_RELEASES_URL);
    link.setAttribute('target', '_blank');
    link.setAttribute('rel', 'noopener noreferrer');
    link.append(createDownloadSvg(), document.createTextNode('Open GitHub Releases ↗'));

    foot.appendChild(link);
    card.append(summaryEl, foot);
    li.append(node, card);
    listEl.appendChild(li);
  }

  /* ------------------------------------------------------------------------
     1. Live ./latest.json APK Auto-Update Hydration & Upgrade Timeline
     ------------------------------------------------------------------------ */
  async function hydrateLatestRelease() {
    const statusPill = document.querySelector('[data-release-status-pill]');

    try {
      const response = await fetch(`./latest.json?t=${Date.now()}`, {
        cache: 'no-store',
        headers: { Accept: 'application/json' },
      });
      if (!response.ok) throw new Error(`HTTP ${response.status}`);

      const data = await response.json();
      const rawVersion = String(data.versionName || data.version || '').trim();
      const versionLabel = rawVersion ? (rawVersion.startsWith('v') ? rawVersion : `v${rawVersion}`) : 'Latest';
      const buildCode = data.versionCode ?? data.build ?? '';
      const apkUrlCandidate = data.downloadUrl || data.apkUrl || '';
      const hasDirectApk = isSafeHttpsUrl(apkUrlCandidate);
      const safeApkUrl = hasDirectApk ? apkUrlCandidate.trim() : FALLBACK_RELEASES_URL;
      const safeFileName = sanitizeFileName(data.fileName, rawVersion, buildCode);
      const notesText = String(data.releaseNotes || data.notes || 'Fresh signed Android build ready for download.').trim();
      const publishedRaw = data.publishedAt || data.updatedAt || '';
      const publishedFull =
        (typeof data.publishedAtIst === 'string' && data.publishedAtIst.trim()) ||
        formatTimestampFull(publishedRaw);
      const apkSizeRaw = data.apkSize || data.sizeBytes || data.fileSize || '';

      document.querySelectorAll('[data-apk-link]').forEach((link) => {
        link.setAttribute('href', safeApkUrl);
        if (hasDirectApk) {
          link.setAttribute('download', safeFileName);
        } else {
          link.removeAttribute('download');
        }
      });

      setAllText('[data-version-short]', versionLabel);
      setAllText('[data-version-name]', versionLabel);
      setAllText('[data-version-build]', buildCode ? `Build ${buildCode}` : 'Latest Build');
      setAllText(
        '[data-version-pill]',
        buildCode ? `LIVE RELEASE · ${versionLabel} (BUILD ${buildCode})` : `LIVE RELEASE · ${versionLabel}`
      );
      setAllText('[data-apk-filename]', safeFileName);
      setAllText('[data-published-at]', formatReleaseDate(publishedRaw));
      setAllText('[data-published-full]', publishedFull);
      setAllText('[data-apk-size]', formatBytes(apkSizeRaw));
      setAllText('[data-release-notes]', notesText);

      // Optional older 32-bit Android APK link
      const arm32Url = data.armeabiV7aUrl || data.apk32Url || '';
      const arm32Wrap = document.querySelector('[data-android-32bit-wrap]');
      const arm32Link = document.querySelector('[data-android-32bit-link]');
      if (arm32Wrap && arm32Link && isSafeHttpsUrl(arm32Url)) {
        arm32Link.setAttribute('href', arm32Url.trim());
        arm32Wrap.hidden = false;
      }

      // Optional Android SHA-256 checksum
      const androidSha = String(data.sha256 || '').trim();
      const androidShaWrap = document.querySelector('[data-android-sha-wrap]');
      if (androidShaWrap && androidSha) {
        setAllText('[data-android-sha]', androidSha);
        androidShaWrap.hidden = false;
      }

      // Windows Ludo Edition card hydration (graceful Building / Coming soon fallback)
      const win = data.windows && typeof data.windows === 'object' ? data.windows : null;
      const winUrl = win && isSafeHttpsUrl(win.downloadUrl) ? win.downloadUrl.trim() : '';
      const winLink = document.querySelector('[data-win-link]');
      if (win && winUrl && winLink) {
        const winVerRaw = String(win.versionName || '').trim();
        const winVer = winVerRaw ? (winVerRaw.startsWith('v') ? winVerRaw : `v${winVerRaw}`) : 'Latest';
        const winCode = win.versionCode ? `Build ${win.versionCode}` : 'x64 MSI';
        const winFile = String(win.fileName || `Morgan-Ludo-${winVer}-windows-x64.msi`).trim();
        const winSize = win.sizeBytes ? formatBytes(win.sizeBytes, 'Windows MSI', '64-bit Installer') : '64-bit Installer';
        const winPublished = (typeof win.publishedAtIst === 'string' && win.publishedAtIst.trim()) ||
          formatReleaseDate(win.publishedAt || '');
        winLink.setAttribute('href', winUrl);
        winLink.setAttribute('download', winFile);
        winLink.classList.remove('is-disabled');
        winLink.removeAttribute('aria-disabled');
        winLink.removeAttribute('tabindex');
        setAllText('[data-win-version]', winVer);
        setAllText('[data-win-build]', winCode);
        setAllText('[data-win-filename]', winFile);
        setAllText('[data-win-size]', winSize);
        setAllText('[data-win-published]', winPublished);
        setAllText('[data-win-cta]', `Download MSI (${winVer})`);

        const winSha = String(win.sha256 || '').trim();
        const winShaWrap = document.querySelector('[data-win-sha-wrap]');
        if (winShaWrap && winSha) {
          setAllText('[data-win-sha]', winSha);
          winShaWrap.hidden = false;
        }
      } else if (winLink) {
        winLink.removeAttribute('href');
        winLink.removeAttribute('download');
        winLink.classList.add('is-disabled');
        winLink.setAttribute('aria-disabled', 'true');
        winLink.setAttribute('tabindex', '-1');
        setAllText('[data-win-build]', 'Building soon');
        setAllText('[data-win-published]', 'Awaiting first CI build');
        setAllText('[data-win-cta]', 'Building / Coming soon');
      }

      document.querySelectorAll('[data-copy-sha]').forEach((btn) => {
        if (btn.dataset.bound === '1') return;
        btn.dataset.bound = '1';
        btn.addEventListener('click', async () => {
          const target = btn.getAttribute('data-copy-sha') === 'windows' ? '[data-win-sha]' : '[data-android-sha]';
          const codeEl = document.querySelector(target);
          if (!codeEl || !codeEl.textContent) return;
          try {
            await navigator.clipboard.writeText(codeEl.textContent.trim());
            const prev = btn.textContent;
            btn.textContent = 'Copied';
            setTimeout(() => { btn.textContent = prev; }, 1600);
          } catch (_e) {
            // Clipboard unavailable
          }
        });
      });

      renderUpgradeTimeline(data);

      if (statusPill) {
        statusPill.classList.remove('is-fallback');
      }
    } catch (_err) {
      document.querySelectorAll('[data-apk-link]').forEach((link) => {
        link.setAttribute('href', FALLBACK_RELEASES_URL);
        link.removeAttribute('download');
      });
      setAllText('[data-version-pill]', 'GITHUB RELEASES · LIVE FEED OFFLINE');
      setAllText('[data-published-at]', 'Check GitHub Releases');
      setAllText('[data-published-full]', 'Check GitHub Releases');
      setAllText('[data-apk-size]', 'Direct Signed APK');
      setAllText(
        '[data-release-notes]',
        'Could not reach latest.json right now—all Download buttons point directly to the latest GitHub Release.'
      );
      renderTimelineFallback();
      if (statusPill) {
        statusPill.classList.add('is-fallback');
      }
    }
  }

  /* ------------------------------------------------------------------------
     2. Mobile Navbar Drawer
     ------------------------------------------------------------------------ */
  function initMobileNav() {
    const toggle = document.getElementById('nav-toggle');
    const drawer = document.getElementById('mobile-drawer');
    if (!toggle || !drawer) return;

    function closeDrawer() {
      drawer.classList.remove('is-open');
      drawer.hidden = true;
      toggle.setAttribute('aria-expanded', 'false');
    }

    toggle.addEventListener('click', () => {
      const open = toggle.getAttribute('aria-expanded') === 'true';
      if (open) {
        closeDrawer();
      } else {
        drawer.hidden = false;
        drawer.classList.add('is-open');
        toggle.setAttribute('aria-expanded', 'true');
      }
    });

    drawer.querySelectorAll('a').forEach((a) => {
      a.addEventListener('click', closeDrawer);
    });
  }

  /* ------------------------------------------------------------------------
     3. Interactive 3D Pointer Tilt on Hero Chess Flex Card
     ------------------------------------------------------------------------ */
  function initHeroTilt() {
    if (REDUCED_MOTION) return;
    if (window.matchMedia && !window.matchMedia('(pointer: fine)').matches) return;

    const shell = document.getElementById('hero-tilt-shell');
    if (!shell) return;

    shell.addEventListener('pointermove', (e) => {
      const rect = shell.getBoundingClientRect();
      const x = (e.clientX - rect.left) / rect.width - 0.5;
      const y = (e.clientY - rect.top) / rect.height - 0.5;
      const rotateY = (x * 13).toFixed(2);
      const rotateX = (-y * 11).toFixed(2);
      shell.style.transform = `rotateX(${rotateX}deg) rotateY(${rotateY}deg) scale(1.015)`;
    });

    shell.addEventListener('pointerleave', () => {
      shell.style.transform = 'rotateX(0deg) rotateY(0deg) scale(1)';
    });
  }

  /* ------------------------------------------------------------------------
     4. Interactive 4-Game Arena Switcher
     ------------------------------------------------------------------------ */
  const GAMES_DATA = {
    chess: {
      badge: 'TOURNAMENT GREEN · NEO PIECES',
      players: '2 PLAYERS · BULLET / BLITZ / RAPID',
      title: 'CHESS + FULL POST-GAME REVIEW',
      desc: 'Tournament Sage Green & Warm Cream board paired with crisp geometric Neo silhouettes, live clocks, premoves, Elo rating tracking, and a full post-match engine review with Brilliant, Great, Best, and Blunder classifications.',
      features: [
        'Tournament Green & Cream 8×8 board with crisp Neo vector pieces and legal-move dots.',
        'Post-Game Review: accuracy %, estimated Elo, ECO opening name, and move-by-move eval graph.',
        'One-tap 9:16 Chess Flex Card export right after checkmate or resignation.',
      ],
      captionLeft: 'TOURNAMENT GREEN · 10+0 RAPID',
      captionRight: '!! BRILLIANT MOVE',
      svg: `
        <svg viewBox="0 0 320 200" width="320" height="200" role="img" aria-label="Tournament Green Chess board preview">
          <rect width="320" height="200" fill="#161210" />
          <g transform="translate(60 10)">
            <rect x="0" y="0" width="200" height="180" fill="#EEEED2" />
            <rect x="25" y="0" width="25" height="22.5" fill="#769656"/><rect x="75" y="0" width="25" height="22.5" fill="#769656"/><rect x="125" y="0" width="25" height="22.5" fill="#769656"/><rect x="175" y="0" width="25" height="22.5" fill="#769656"/>
            <rect x="0" y="22.5" width="25" height="22.5" fill="#769656"/><rect x="50" y="22.5" width="25" height="22.5" fill="#769656"/><rect x="100" y="22.5" width="25" height="22.5" fill="#769656"/><rect x="150" y="22.5" width="25" height="22.5" fill="#769656"/>
            <rect x="25" y="45" width="25" height="22.5" fill="#769656"/><rect x="75" y="45" width="25" height="22.5" fill="#769656"/><rect x="125" y="45" width="25" height="22.5" fill="#769656"/><rect x="175" y="45" width="25" height="22.5" fill="#769656"/>
            <rect x="0" y="67.5" width="25" height="22.5" fill="#769656"/><rect x="50" y="67.5" width="25" height="22.5" fill="#769656"/><rect x="100" y="67.5" width="25" height="22.5" fill="#769656"/><rect x="150" y="67.5" width="25" height="22.5" fill="#769656"/>
            <rect x="25" y="90" width="25" height="22.5" fill="#769656"/><rect x="75" y="90" width="25" height="22.5" fill="#769656"/><rect x="125" y="90" width="25" height="22.5" fill="#769656"/><rect x="175" y="90" width="25" height="22.5" fill="#769656"/>
            <rect x="0" y="112.5" width="25" height="22.5" fill="#769656"/><rect x="50" y="112.5" width="25" height="22.5" fill="#769656"/><rect x="100" y="112.5" width="25" height="22.5" fill="#769656"/><rect x="150" y="112.5" width="25" height="22.5" fill="#769656"/>
            <rect x="25" y="135" width="25" height="22.5" fill="#769656"/><rect x="75" y="135" width="25" height="22.5" fill="#769656"/><rect x="125" y="135" width="25" height="22.5" fill="#769656"/><rect x="175" y="135" width="25" height="22.5" fill="#769656"/>
            <rect x="0" y="157.5" width="25" height="22.5" fill="#769656"/><rect x="50" y="157.5" width="25" height="22.5" fill="#769656"/><rect x="100" y="157.5" width="25" height="22.5" fill="#769656"/><rect x="150" y="157.5" width="25" height="22.5" fill="#769656"/>
            <rect x="100" y="90" width="25" height="22.5" fill="#F6F669" opacity="0.72" />
            <rect x="100" y="135" width="25" height="22.5" fill="#BACA44" opacity="0.72" />
            <circle cx="112.5" cy="101.2" r="7" fill="#FFFFFF" stroke="#2E2E2E" stroke-width="2.2" />
            <circle cx="112.5" cy="56.2" r="7" fill="#3A3A3A" stroke="#161210" stroke-width="2" />
            <circle cx="162.5" cy="11.2" r="7.5" fill="#3A3A3A" stroke="#161210" stroke-width="2" />
            <circle cx="162.5" cy="168.7" r="7.5" fill="#FFFFFF" stroke="#2E2E2E" stroke-width="2.2" />
            <line x1="112.5" y1="146" x2="112.5" y2="108" stroke="#E85D2A" stroke-width="3.5" stroke-linecap="round" />
          </g>
        </svg>`,
    },
    ludo: {
      badge: '4-CORNER CHAOS · SAFE STARS',
      players: '2 TO 4 PLAYERS · LIVE VOICE',
      title: 'LUDO 2P–4P ARENA',
      desc: 'Butter-smooth token hops, spring-physics dice rolls, safe-star sanctuaries, capture knockouts, and automatic turn pacing designed for loud late-night group calls.',
      features: [
        'Supports 2P, 3P, and 4P matches launched directly from any DM or Group Chat.',
        'Pre-baked board canvas keeps dice rolls and token hops locked to 60–120 fps.',
        'Instant victory Flex Card tracking captures, safe landings, and 4/4 home finish.',
      ],
      captionLeft: '4P ROOM · DICE ROLLED 6!',
      captionRight: 'SAFE STAR PROTECTED ★',
      svg: `
        <svg viewBox="0 0 320 200" width="320" height="200" role="img" aria-label="Ludo four-quadrant board preview">
          <rect width="320" height="200" fill="#161210" />
          <g transform="translate(70 10)">
            <rect width="180" height="180" rx="6" fill="#F5EDE0" stroke="#161210" stroke-width="3"/>
            <rect x="4" y="4" width="66" height="66" rx="4" fill="#E85D2A"/>
            <rect x="110" y="4" width="66" height="66" rx="4" fill="#34D399"/>
            <rect x="4" y="110" width="66" height="66" rx="4" fill="#38BDF8"/>
            <rect x="110" y="110" width="66" height="66" rx="4" fill="#FFD426"/>
            <polygon points="70,70 110,70 90,90" fill="#34D399"/>
            <polygon points="110,70 110,110 90,90" fill="#FFD426"/>
            <polygon points="110,110 70,110 90,90" fill="#38BDF8"/>
            <polygon points="70,110 70,70 90,90" fill="#E85D2A"/>
            <circle cx="24" cy="24" r="7" fill="#F5EDE0" stroke="#161210" stroke-width="2"/>
            <circle cx="50" cy="50" r="7" fill="#F5EDE0" stroke="#161210" stroke-width="2"/>
            <circle cx="130" cy="24" r="7" fill="#F5EDE0" stroke="#161210" stroke-width="2"/>
            <circle cx="156" cy="50" r="7" fill="#F5EDE0" stroke="#161210" stroke-width="2"/>
            <circle cx="24" cy="130" r="7" fill="#F5EDE0" stroke="#161210" stroke-width="2"/>
            <circle cx="156" cy="156" r="7" fill="#F5EDE0" stroke="#161210" stroke-width="2"/>
            <circle cx="90" cy="40" r="8" fill="#E85D2A" stroke="#161210" stroke-width="2.5"/>
            <circle cx="142" cy="90" r="8" fill="#34D399" stroke="#161210" stroke-width="2.5"/>
          </g>
        </svg>`,
    },
    snakes: {
      badge: '100-TILE RACE · CLIMB & SLIDE',
      players: '2 TO 4 PLAYERS · INSTANT REMATCH',
      title: 'SNAKES & LADDERS',
      desc: 'Classic 1-to-100 chaos reimagined with crisp custom paths, snappy dice rolls, dramatic snake-drop animations, and live voice reactions when tile 99 sends your rival tumbling.',
      features: [
        'Crystal-clear numbered 10×10 board baked once to local cache for zero-frame-drop climbs.',
        'Distinct visual ladders and bold snakes so every shortcut and trap reads at a glance.',
        'Smart turn timers keep 4-player rooms brisk and impossible to stall.',
      ],
      captionLeft: 'TILE 28 → LADDER TO 84!',
      captionRight: 'AVOID TILE 99 SNAKE',
      svg: `
        <svg viewBox="0 0 320 200" width="320" height="200" role="img" aria-label="Snakes and Ladders board preview">
          <rect width="320" height="200" fill="#161210" />
          <g transform="translate(60 12)">
            <rect width="200" height="176" rx="8" fill="#FAF5E8" stroke="#161210" stroke-width="3"/>
            <g stroke="#161210" stroke-width="1.2" opacity="0.22">
              <line x1="40" y1="0" x2="40" y2="176"/><line x1="80" y1="0" x2="80" y2="176"/><line x1="120" y1="0" x2="120" y2="176"/><line x1="160" y1="0" x2="160" y2="176"/>
              <line x1="0" y1="35" x2="200" y2="35"/><line x1="0" y1="70" x2="200" y2="70"/><line x1="0" y1="105" x2="200" y2="105"/><line x1="0" y1="140" x2="200" y2="140"/>
            </g>
            <!-- Ladder -->
            <line x1="32" y1="152" x2="72" y2="48" stroke="#8F2E14" stroke-width="5" stroke-linecap="round"/>
            <line x1="48" y1="156" x2="88" y2="52" stroke="#8F2E14" stroke-width="5" stroke-linecap="round"/>
            <line x1="39" y1="132" x2="55" y2="136" stroke="#8F2E14" stroke-width="3.5"/>
            <line x1="48" y1="106" x2="64" y2="110" stroke="#8F2E14" stroke-width="3.5"/>
            <line x1="57" y1="80" x2="73" y2="84" stroke="#8F2E14" stroke-width="3.5"/>
            <!-- Snake -->
            <path d="M 164 26 C 122 50, 184 92, 134 128 C 110 144, 138 158, 120 164" fill="none" stroke="#E85D2A" stroke-width="8" stroke-linecap="round"/>
            <circle cx="164" cy="26" r="7" fill="#E85D2A" stroke="#161210" stroke-width="2"/>
            <circle cx="78" cy="48" r="8" fill="#B8F227" stroke="#161210" stroke-width="2.5"/>
            <circle cx="144" cy="148" r="8" fill="#38BDF8" stroke="#161210" stroke-width="2.5"/>
          </g>
        </svg>`,
    },
    dots: {
      badge: 'CHAIN-CAPTURE STRATEGY',
      players: '2 TO 4 PLAYERS · FAST ROUNDS',
      title: 'DOTS & BOXES',
      desc: 'Pure tactical warfare on a razor-sharp dot grid. Set double-cross traps, chain 8-box sweeps in a single turn, and claim the board in your signature color.',
      features: [
        'Generous touch hit-targets make drawing edges effortless even on compact phones.',
        'Instant chain-combo highlights and bonus-turn feedback when you close a box.',
        'Quick 3-minute rounds perfect for waiting in line or settling chat debates.',
      ],
      captionLeft: 'COMBO CHAIN · +4 BOXES',
      captionRight: 'YOUR TURN AGAIN ⚡',
      svg: `
        <svg viewBox="0 0 320 200" width="320" height="200" role="img" aria-label="Dots and Boxes grid preview">
          <rect width="320" height="200" fill="#161210" />
          <g transform="translate(65 20)">
            <rect x="16" y="16" width="52" height="52" fill="#B8F227" opacity="0.9"/>
            <rect x="68" y="16" width="52" height="52" fill="#B8F227" opacity="0.9"/>
            <rect x="120" y="68" width="52" height="52" fill="#E85D2A" opacity="0.9"/>
            <rect x="68" y="68" width="52" height="52" fill="#34D399" opacity="0.28"/>
            <g stroke="#F5EDE0" stroke-width="4.5" stroke-linecap="round">
              <line x1="16" y1="16" x2="120" y2="16"/>
              <line x1="16" y1="68" x2="172" y2="68"/>
              <line x1="120" y1="120" x2="172" y2="120"/>
              <line x1="16" y1="16" x2="16" y2="68"/>
              <line x1="68" y1="16" x2="68" y2="120"/>
              <line x1="120" y1="16" x2="120" y2="120"/>
              <line x1="172" y1="68" x2="172" y2="120"/>
            </g>
            <line x1="68" y1="120" x2="120" y2="120" stroke="#FFD426" stroke-width="4.5" stroke-dasharray="6 6" stroke-linecap="round"/>
            <g fill="#F5EDE0" stroke="#161210" stroke-width="2">
              <circle cx="16" cy="16" r="6"/><circle cx="68" cy="16" r="6"/><circle cx="120" cy="16" r="6"/><circle cx="172" cy="16" r="6"/>
              <circle cx="16" cy="68" r="6"/><circle cx="68" cy="68" r="6"/><circle cx="120" cy="68" r="6"/><circle cx="172" cy="68" r="6"/>
              <circle cx="16" cy="120" r="6"/><circle cx="68" cy="120" r="6"/><circle cx="120" cy="120" r="6"/><circle cx="172" cy="120" r="6"/>
            </g>
          </g>
        </svg>`,
    },
  };

  function initGameArena() {
    const tabs = document.querySelectorAll('[data-game-tab]');
    const cards = document.querySelectorAll('[data-game-card-jump]');
    const badgeEl = document.getElementById('game-spot-badge');
    const playersEl = document.getElementById('game-spot-players');
    const titleEl = document.getElementById('game-spot-title');
    const descEl = document.getElementById('game-spot-desc');
    const listEl = document.getElementById('game-feature-list');
    const stageEl = document.getElementById('game-visual-stage');

    if (!tabs.length || !titleEl || !listEl || !stageEl) return;

    function selectGame(key) {
      const game = GAMES_DATA[key];
      if (!game) return;

      tabs.forEach((btn) => {
        btn.setAttribute('aria-selected', String(btn.dataset.gameTab === key));
      });

      badgeEl.textContent = game.badge;
      playersEl.textContent = game.players;
      titleEl.textContent = game.title;
      descEl.textContent = game.desc;

      listEl.textContent = '';
      game.features.forEach((feat, idx) => {
        const li = document.createElement('li');
        const num = document.createElement('span');
        num.className = 'bullet-badge';
        num.textContent = `0${idx + 1}`;
        const span = document.createElement('span');
        span.textContent = feat;
        li.append(num, span);
        listEl.appendChild(li);
      });

      // game.svg is a hardcoded static developer-authored vector illustration
      stageEl.innerHTML = `<div class="mini-board-wrap">${game.svg}</div><div class="stage-caption"><span></span><span></span></div>`;
      const captionSpans = stageEl.querySelectorAll('.stage-caption span');
      if (captionSpans[0]) captionSpans[0].textContent = game.captionLeft;
      if (captionSpans[1]) captionSpans[1].textContent = game.captionRight;
    }

    tabs.forEach((btn) => {
      btn.addEventListener('click', () => selectGame(btn.dataset.gameTab));
    });

    cards.forEach((card) => {
      card.addEventListener('click', () => {
        selectGame(card.dataset.gameCardJump);
        const gamesSection = document.getElementById('games');
        if (gamesSection) gamesSection.scrollIntoView({ behavior: REDUCED_MOTION ? 'auto' : 'smooth' });
      });
    });
  }

  /* ------------------------------------------------------------------------
     5. Interactive 5-Second Physics Truth & Dare Spin Wheel
     ------------------------------------------------------------------------ */
  const TD_PROMPTS = {
    TRUTH: [
      'Who in this group chat makes the worst excuse right after losing a Ludo match?',
      'What is the pettiest chess rematch you ever demanded at 2 AM?',
      'Which friend in this call would you never trust to save you in Snakes & Ladders?',
      'Reveal the most chaotic voice note you almost sent to this group.',
    ],
    DARE: [
      'Narrate your next three Chess moves on 48 kHz live voice like a World Cup commentator.',
      'Draw a self-portrait on the Chat Doodle Pad in 15 seconds and send it now.',
      'Let the group vote on your next opening move via a Live Poll.',
      'Play your next Ludo turn speaking only in dramatic movie trailer voice.',
    ],
  };

  function initTruthOrDareWheel() {
    const wheel = document.getElementById('td-wheel-svg');
    const pointer = document.getElementById('td-wheel-pointer');
    const spinBtn = document.getElementById('td-spin-btn');
    const resultPill = document.getElementById('td-result-pill');
    const promptBox = document.getElementById('td-prompt-box');

    if (!wheel || !spinBtn || !resultPill || !promptBox) return;

    let currentAngle = 0;
    let spinning = false;

    // Wedges clockwise from 12 o'clock: 0..60 DARE, 60..120 TRUTH, 120..180 DARE, 180..240 TRUTH, 240..300 DARE, 300..360 TRUTH
    function getOutcomeForAngle(deg) {
      const normalized = ((360 - (deg % 360)) + 360) % 360;
      const slice = Math.floor(normalized / 60) % 6;
      return slice % 2 === 0 ? 'DARE' : 'TRUTH';
    }

    spinBtn.addEventListener('click', () => {
      if (spinning) return;
      spinning = true;
      spinBtn.disabled = true;
      resultPill.textContent = 'SPINNING · 5S DECELERATION…';
      promptBox.textContent = 'Pegs ticking… locking in your group prompt!';

      const extraSpins = 360 * (5 + Math.floor(Math.random() * 3));
      const targetOffset = Math.floor(Math.random() * 360);
      const startAngle = currentAngle;
      const targetAngle = startAngle + extraSpins + targetOffset;
      const duration = REDUCED_MOTION ? 250 : 5000;
      const startTime = performance.now();
      let lastSector = Math.floor(startAngle / 60);

      function step(now) {
        const elapsed = now - startTime;
        const t = Math.min(1, elapsed / duration);
        // Quartic ease-out for heavy physical wheel deceleration
        const eased = 1 - Math.pow(1 - t, 4);
        const angle = startAngle + (targetAngle - startAngle) * eased;
        wheel.style.transform = `rotate(${angle.toFixed(2)}deg)`;

        const sector = Math.floor(angle / 60);
        if (sector !== lastSector && pointer) {
          lastSector = sector;
          pointer.classList.add('is-ticking');
          window.setTimeout(() => pointer.classList.remove('is-ticking'), 70);
        }

        if (t < 1) {
          requestAnimationFrame(step);
        } else {
          currentAngle = targetAngle % 360;
          const kind = getOutcomeForAngle(currentAngle);
          const pool = TD_PROMPTS[kind];
          const chosen = pool[Math.floor(Math.random() * pool.length)];
          resultPill.textContent = `LANDED ON ${kind} · 10S PREP`;
          promptBox.textContent = chosen;
          spinning = false;
          spinBtn.disabled = false;
        }
      }

      requestAnimationFrame(step);
    });
  }

  /* ------------------------------------------------------------------------
     6. World Privacy Toggle Demo
     ------------------------------------------------------------------------ */
  function initPrivacyToggle() {
    const btn = document.getElementById('world-privacy-toggle');
    const status = document.getElementById('world-privacy-status');
    if (!btn || !status) return;

    btn.addEventListener('click', () => {
      const next = btn.getAttribute('aria-pressed') !== 'true';
      btn.setAttribute('aria-pressed', String(next));
      status.textContent = next
        ? 'VISIBLE IN DIRECTORY · TAP TO TEST'
        : 'HIDDEN FROM WORLD · FRIENDS ONLY';
      status.style.color = next ? '#B8F227' : '#FFD426';
    });
  }

  /* ------------------------------------------------------------------------
     7. Live 3-Theme Phone Previewer & 4-Palette Flex Card Switcher
     ------------------------------------------------------------------------ */
  const THEME_META = {
    espresso: {
      badge: 'GLOBAL APP THEME · ESPRESSO & TERRACOTTA',
      desc: 'Espresso Dark wraps the entire app in warm roast tones with bold Terracotta actions.',
    },
    oat: {
      badge: 'GLOBAL APP THEME · OAT PAPER & MATCHA',
      desc: 'Oat Paper Light pairs tactile warm parchment with crisp Matcha accents for bright daylight sessions.',
    },
    carnival: {
      badge: 'SCOPED CHAT-ONLY THEME · MIDNIGHT CARNIVAL',
      desc: 'Midnight Carnival transforms your active chat room into deep teal & glowing mint without altering the rest of the app.',
    },
  };

  const PALETTE_LABELS = {
    acid: 'ACID PAPER',
    terracotta: 'TERRACOTTA',
    cobalt: 'COBALT POP',
    volt: 'MIDNIGHT VOLT',
  };

  function initStudioSwitchers() {
    const themeButtons = document.querySelectorAll('[data-theme-choice]');
    const phone = document.getElementById('theme-phone-frame');
    const scopeBadge = document.getElementById('theme-scope-badge');
    const themeDesc = document.getElementById('theme-desc');

    themeButtons.forEach((btn) => {
      btn.addEventListener('click', () => {
        const key = btn.dataset.themeChoice;
        if (!THEME_META[key] || !phone) return;
        phone.dataset.theme = key;
        if (scopeBadge) scopeBadge.textContent = THEME_META[key].badge;
        if (themeDesc) themeDesc.textContent = THEME_META[key].desc;
        themeButtons.forEach((b) => b.setAttribute('aria-pressed', String(b === btn)));
      });
    });

    const paletteButtons = document.querySelectorAll('[data-palette-choice]');
    const storyCard = document.getElementById('story-flex-card');
    const paletteLabel = document.getElementById('story-palette-label');

    paletteButtons.forEach((btn) => {
      btn.addEventListener('click', () => {
        const key = btn.dataset.paletteChoice;
        if (!PALETTE_LABELS[key] || !storyCard) return;
        storyCard.dataset.palette = key;
        if (paletteLabel) paletteLabel.textContent = PALETTE_LABELS[key];
        paletteButtons.forEach((b) => b.setAttribute('aria-pressed', String(b === btn)));
      });
    });
  }

  /* ------------------------------------------------------------------------
     8. Brutalist FAQ Accordion
     ------------------------------------------------------------------------ */
  function initFaqAccordion() {
    const triggers = document.querySelectorAll('[data-faq-trigger]');
    triggers.forEach((btn) => {
      btn.addEventListener('click', () => {
        const expanded = btn.getAttribute('aria-expanded') === 'true';
        const panelId = btn.getAttribute('aria-controls');
        const panel = panelId ? document.getElementById(panelId) : null;
        btn.setAttribute('aria-expanded', String(!expanded));
        if (panel) panel.hidden = expanded;
      });
    });
  }

  /* ------------------------------------------------------------------------
     9. Scroll Reveal Stagger & Sticky Mobile Download Bar
     ------------------------------------------------------------------------ */
  function initObservers() {
    const reveals = document.querySelectorAll('.reveal');
    if (REDUCED_MOTION || !('IntersectionObserver' in window)) {
      reveals.forEach((el) => el.classList.add('is-in'));
    } else {
      const revealObs = new IntersectionObserver(
        (entries) => {
          entries.forEach((entry) => {
            if (entry.isIntersecting) {
              entry.target.classList.add('is-in');
              revealObs.unobserve(entry.target);
            }
          });
        },
        { threshold: 0.12, rootMargin: '0px 0px -30px 0px' }
      );
      reveals.forEach((el) => revealObs.observe(el));
    }

    const hero = document.getElementById('hero-section');
    const stickyBar = document.getElementById('mobile-sticky-bar');
    if (hero && stickyBar && 'IntersectionObserver' in window) {
      const barObs = new IntersectionObserver(
        (entries) => {
          entries.forEach((entry) => {
            stickyBar.classList.toggle('is-visible', !entry.isIntersecting);
          });
        },
        { threshold: 0.08 }
      );
      barObs.observe(hero);
    }
  }

  /* ------------------------------------------------------------------------
     Boot
     ------------------------------------------------------------------------ */
  document.addEventListener('DOMContentLoaded', () => {
    hydrateLatestRelease();
    initMobileNav();
    initHeroTilt();
    initGameArena();
    initTruthOrDareWheel();
    initPrivacyToggle();
    initStudioSwitchers();
    initFaqAccordion();
    initObservers();
  });
})();

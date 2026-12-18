(() => {
  const REPO = 'AMIRspel/Xenet';
  const FALLBACK_TAG = 'v1.3';
  const FALLBACK_VER = '1.3';

  const T = {
    fa: {
      title: 'Xenet — دانلود رایگان کلاینت سریع VPN',
      subtitle: 'سریع، سبک و رایگان برای اندروید، ویندوز و لینوکس',
      lang_btn: 'English',
      theme_light: 'روشن',
      theme_dark: 'تاریک',
      tab_android: 'اندروید',
      tab_windows: 'ویندوز',
      tab_linux: 'لینوکس',
      hl_1: 'پشتیبانی از تمام کانفیگ‌های V2Ray و SSH',
      hl_2: 'انتخاب و پیدا کردن بهترین کانفیگ برای اینترنت شما',
      hl_3: 'سبک بودن کلاینت و سرعت‌دهی به کانفیگ شما',
      more_features: 'برای دیدن قابلیت‌های بیشتر...',
      ft_ch: 'کانال تلگرام',
      ft_bot: 'ربات',
      ft_sup: 'پشتیبانی',
      ft_copy: 'Xenet · دانلود رسمی از GitHub Releases',
      copied: 'دستور نصب لینوکس کپی شد!',
      btn: {
        android: 'دانلود برای اندروید',
        windows: 'دانلود برای ویندوز (.zip)',
        linux: 'دانلود برای لینوکس (.deb)',
      },
      tar: 'نسخه پرتابل (.tar.gz)',
      copy_deb: 'کپی دستور نصب',
      m_title: 'ممنون که Xenet را انتخاب کردید!',
      m_thanks: 'دانلود شما شروع شد. اگر هرگونه مشکل، باگ یا پیشنهادی برای بهتر شدن کلاینت داشتید، حتماً به پشتیبانی ما اطلاع دهید. همچنین یادتان نرود در صفحه گیت‌هاب به پروژه ما ستاره (Star) بدهید!',
      m_play_title: 'نکته نصب در اندروید (سپر امنیتی گوگل)',
      m_play_body: 'هنگام نصب ممکن است پیام سپر امنیتی گوگل (Google Play Protect) نمایش داده شود. برای اطمینان کامل و خیال راحت می‌توانید دکمه «اسکن برنامه» (Scan app) را بزنید تا گوگل پلی کلاینت Xenet را بررسی و امن بودن آن را تأیید کند.',
      m_btn_star: 'ستاره دادن در گیت‌هاب',
      m_btn_sup: 'ارسال باگ یا پیشنهاد به پشتیبانی',
    },
    en: {
      title: 'Xenet — Free, Fast VPN Client',
      subtitle: 'Fast, lightweight & free for Android, Windows & Linux',
      lang_btn: 'فارسی',
      theme_light: 'Light',
      theme_dark: 'Dark',
      tab_android: 'Android',
      tab_windows: 'Windows',
      tab_linux: 'Linux',
      hl_1: 'Full support for all V2Ray & SSH configs',
      hl_2: 'Smartly finds the fastest config for your internet',
      hl_3: 'Ultra-lightweight client that boosts your connection',
      more_features: 'See more features...',
      ft_ch: 'Channel',
      ft_bot: 'Bot',
      ft_sup: 'Support',
      ft_copy: 'Xenet · Official GitHub Releases',
      copied: 'Linux install command copied!',
      btn: {
        android: 'Download for Android',
        windows: 'Download for Windows (.zip)',
        linux: 'Download for Linux (.deb)',
      },
      tar: 'Portable (.tar.gz)',
      copy_deb: 'Copy install cmd',
      m_title: 'Thank you for choosing Xenet!',
      m_thanks: 'Your download has started. If you run into any bug or have a suggestion, please let our support team know. Also, don’t forget to visit our GitHub page and leave us a Star!',
      m_play_title: 'Android Install Tip (Google Play Protect)',
      m_play_body: 'During installation, Google Play Protect may prompt a warning for apps installed outside the Play Store. For full peace of mind, feel free to tap "Scan app" so Google Play verifies Xenet is completely safe.',
      m_btn_star: 'Star Xenet on GitHub',
      m_btn_sup: 'Report a bug or suggest a feature',
    },
  };

  let lang = localStorage.getItem('xenet-lang') || 'fa';
  let theme = localStorage.getItem('xenet-theme') || 'dark';
  let ver = FALLBACK_VER;
  let links = makeFallback(FALLBACK_TAG, FALLBACK_VER);
  let toastTimer = null;

  const $ = (id) => document.getElementById(id);

  function makeFallback(t, v) {
    const base = `https://github.com/${REPO}/releases/download/${t}`;
    return {
      androidUni: { url: `${base}/Xenet-${v}-universal.apk`, size: '' },
      androidArm64: { url: `${base}/Xenet-${v}-arm64-v8a.apk`, size: '' },
      androidArmv7: { url: `${base}/Xenet-${v}-armeabi-v7a.apk`, size: '' },
      windowsZip: { url: `${base}/Xenet-${v}-windows-amd64.zip`, size: '' },
      linuxDeb: { url: `${base}/Xenet-${v}-linux-amd64.deb`, size: '' },
      linuxTar: { url: `${base}/Xenet-${v}-linux-amd64.tar.gz`, size: '' },
    };
  }

  function detectOS() {
    const ua = (navigator.userAgent || '').toLowerCase();
    const plat = ((navigator.userAgentData && navigator.userAgentData.platform) || navigator.platform || '').toLowerCase();
    if (ua.includes('android')) return 'android';
    if (ua.includes('win') || plat.includes('win')) return 'windows';
    if ((ua.includes('linux') || plat.includes('linux')) && !ua.includes('android')) return 'linux';
    return 'android';
  }

  let activeOS = detectOS();

  function formatSize(bytes) {
    if (!bytes || bytes <= 0) return '';
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }

  function showToast(msg) {
    const el = $('toast');
    el.textContent = msg;
    el.hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { el.hidden = true; }, 2400);
  }

  function openThankYou(osKind) {
    const note = $('android-play-note');
    note.hidden = osKind !== 'android';
    const dlg = $('dl-modal');
    if (dlg && typeof dlg.showModal === 'function') {
      if (!dlg.open) dlg.showModal();
    }
  }

  function renderDownload(animate) {
    const body = $('dl-body');
    const paint = () => {
      const dict = T[lang];
      const btn = $('dl-btn');
      const label = $('dl-label');
      const size = $('dl-size');
      const sub = $('dl-sub-links');
      label.textContent = dict.btn[activeOS];
      btn.dataset.dlOs = activeOS;
      sub.innerHTML = '';

      if (activeOS === 'android') {
        btn.href = links.androidUni.url;
        size.textContent = links.androidUni.size;
        sub.innerHTML = `
          <a class="sub-chip" href="${links.androidArm64.url}" data-dl-os="android">ARM64</a>
          <a class="sub-chip" href="${links.androidArmv7.url}" data-dl-os="android">ARMv7</a>
        `;
      } else if (activeOS === 'windows') {
        btn.href = links.windowsZip.url;
        size.textContent = links.windowsZip.size;
      } else {
        btn.href = links.linuxDeb.url;
        size.textContent = links.linuxDeb.size;
        sub.innerHTML = `
          <a class="sub-chip" href="${links.linuxTar.url}" data-dl-os="linux">${dict.tar}</a>
          <button type="button" class="sub-chip" id="btn-copy-deb">${dict.copy_deb}</button>
        `;
        const cp = $('btn-copy-deb');
        if (cp) {
          cp.addEventListener('click', async () => {
            const cmd = `sudo apt install ./Xenet-${ver}-linux-amd64.deb`;
            try { await navigator.clipboard.writeText(cmd); showToast(dict.copied); }
            catch (_) { showToast(cmd); }
          });
        }
      }

      sub.querySelectorAll('a[data-dl-os]').forEach((a) => {
        a.addEventListener('click', () => openThankYou(a.dataset.dlOs));
      });

      document.querySelectorAll('.os-tab').forEach((tab) => {
        const on = tab.dataset.os === activeOS;
        tab.classList.toggle('active', on);
        tab.setAttribute('aria-selected', on ? 'true' : 'false');
      });
    };

    if (animate) {
      body.classList.add('fade');
      setTimeout(() => { paint(); body.classList.remove('fade'); }, 140);
    } else {
      paint();
    }
  }

  function updateThemeLabel() {
    $('ic-sun').hidden = theme === 'light';
    $('ic-moon').hidden = theme !== 'light';
    $('theme-label').textContent = theme === 'dark' ? T[lang].theme_light : T[lang].theme_dark;
  }

  function applyTheme(t) {
    theme = t === 'light' ? 'light' : 'dark';
    document.documentElement.setAttribute('data-theme', theme);
    localStorage.setItem('xenet-theme', theme);
    updateThemeLabel();
  }

  function applyLang(next) {
    lang = next === 'en' ? 'en' : 'fa';
    localStorage.setItem('xenet-lang', lang);
    document.documentElement.lang = lang;
    document.documentElement.dir = lang === 'fa' ? 'rtl' : 'ltr';
    document.title = T[lang].title;
    $('lang-label').textContent = T[lang].lang_btn;
    updateThemeLabel();

    document.querySelectorAll('[data-i18n]').forEach((el) => {
      const k = el.getAttribute('data-i18n');
      if (T[lang][k]) el.textContent = T[lang][k];
    });
    renderDownload(false);
  }

  async function syncRelease() {
    try {
      const res = await fetch(`https://api.github.com/repos/${REPO}/releases/latest`, {
        headers: { Accept: 'application/vnd.github+json' },
      });
      if (!res.ok) return;
      const data = await res.json();
      if (!data || !data.tag_name) return;

      const tag = data.tag_name;
      ver = tag.replace(/^v/i, '');
      links = makeFallback(tag, ver);

      const assets = Array.isArray(data.assets) ? data.assets : [];
      const find = (re) => assets.find((a) => a && a.name && re.test(a.name));
      const setA = (key, re) => {
        const a = find(re);
        if (a && a.browser_download_url) links[key] = { url: a.browser_download_url, size: formatSize(a.size) };
      };
      setA('androidUni', /universal\.apk$/i);
      setA('androidArm64', /arm64-v8a\.apk$/i);
      setA('androidArmv7', /armeabi-v7a\.apk$/i);
      setA('windowsZip', /windows.*\.zip$/i);
      setA('linuxDeb', /linux.*\.deb$/i);
      setA('linuxTar', /linux.*\.tar\.gz$/i);

      renderDownload(false);
    } catch (_) {}
  }

  // Animated Floating X, Wi-Fi, and Key Symbols Background
  function initSymbolsBackground() {
    const canvas = $('symbols-canvas');
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    let w = 0, h = 0;
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    function resize() {
      w = window.innerWidth;
      h = window.innerHeight;
      canvas.width = w * dpr;
      canvas.height = h * dpr;
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    }
    resize();
    window.addEventListener('resize', resize);

    const TYPES = ['x', 'wifi', 'key'];
    const COUNT = w < 640 ? 16 : 26;
    const items = [];
    for (let i = 0; i < COUNT; i++) {
      items.push({
        type: TYPES[i % 3],
        x: Math.random() * w,
        y: Math.random() * h,
        size: 16 + Math.random() * 16,
        vx: (Math.random() - 0.5) * 0.4,
        vy: -0.2 - Math.random() * 0.34,
        angle: Math.random() * Math.PI * 2,
        spin: (Math.random() - 0.5) * 0.008,
        alpha: 0.09 + Math.random() * 0.13,
      });
    }

    function drawX(s) {
      const r = s * 0.44;
      ctx.beginPath();
      ctx.moveTo(-r, -r); ctx.lineTo(r, r);
      ctx.moveTo(r, -r); ctx.lineTo(-r, r);
      ctx.stroke();
    }

    function drawWifi(s) {
      const r = s * 0.5;
      ctx.beginPath();
      ctx.arc(0, r * 0.48, r * 0.12, 0, Math.PI * 2);
      ctx.fill();
      [0.42, 0.72, 1.02].forEach((k) => {
        ctx.beginPath();
        ctx.arc(0, r * 0.48, r * k, -Math.PI * 0.78, -Math.PI * 0.22);
        ctx.stroke();
      });
    }

    function drawKey(s) {
      const r = s * 0.24;
      ctx.beginPath();
      ctx.arc(-s * 0.26, 0, r, 0, Math.PI * 2);
      ctx.moveTo(-s * 0.26 + r, 0);
      ctx.lineTo(s * 0.46, 0);
      ctx.moveTo(s * 0.24, 0);
      ctx.lineTo(s * 0.24, s * 0.22);
      ctx.moveTo(s * 0.42, 0);
      ctx.lineTo(s * 0.42, s * 0.18);
      ctx.stroke();
    }

    const reduced = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;

    function tick() {
      if (!document.hidden) {
        ctx.clearRect(0, 0, w, h);
        const rgb = theme === 'light' ? '15, 138, 88' : '52, 211, 153';
        for (const it of items) {
          if (!reduced) {
            it.x += it.vx;
            it.y += it.vy;
            it.angle += it.spin;
            if (it.y < -40) { it.y = h + 40; it.x = Math.random() * w; }
            if (it.x < -40) it.x = w + 40;
            if (it.x > w + 40) it.x = -40;
          }
          ctx.save();
          ctx.translate(it.x, it.y);
          ctx.rotate(it.angle);
          ctx.strokeStyle = `rgba(${rgb}, ${it.alpha})`;
          ctx.fillStyle = `rgba(${rgb}, ${it.alpha})`;
          ctx.lineWidth = 2;
          ctx.lineCap = 'round';
          ctx.lineJoin = 'round';
          if (it.type === 'x') drawX(it.size);
          else if (it.type === 'wifi') drawWifi(it.size);
          else drawKey(it.size);
          ctx.restore();
        }
      }
      if (!reduced) requestAnimationFrame(tick);
    }
    tick();
  }

  document.querySelectorAll('.os-tab').forEach((tab) => {
    tab.addEventListener('click', () => {
      if (tab.dataset.os === activeOS) return;
      activeOS = tab.dataset.os;
      renderDownload(true);
    });
  });

  $('dl-btn').addEventListener('click', () => openThankYou($('dl-btn').dataset.dlOs || activeOS));
  $('btn-close-modal').addEventListener('click', () => $('dl-modal').close());
  $('dl-modal').addEventListener('click', (e) => {
    if (e.target === $('dl-modal')) $('dl-modal').close();
  });

  $('btn-lang').addEventListener('click', () => applyLang(lang === 'fa' ? 'en' : 'fa'));
  $('btn-theme').addEventListener('click', () => applyTheme(theme === 'dark' ? 'light' : 'dark'));

  $('btn-more').addEventListener('click', (e) => {
    e.preventDefault();
    const card = $('dl-card');
    card.scrollIntoView({ behavior: 'smooth', block: 'center' });
    card.classList.add('glow-focus');
    setTimeout(() => card.classList.remove('glow-focus'), 1200);
  });

  applyTheme(theme);
  applyLang(lang);
  initSymbolsBackground();
  syncRelease();
})();

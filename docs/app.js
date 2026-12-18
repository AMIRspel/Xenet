(() => {
  const REPO = 'AMIRspel/Xenet';
  const FALLBACK_TAG = 'v1.3';
  const FALLBACK_VER = '1.3';

  const T = {
    fa: {
      title: 'Xenet — دانلود رایگان کلاینت سریع VPN برای اندروید، ویندوز و لینوکس',
      nav_tg: 'کانال تلگرام',
      hero_line1: 'دانلود مستقیم کلاینت',
      hero_desc: 'سریع، ساده، رایگان و بدون تبلیغ. دستگاه خود را انتخاب کنید و مستقیم از گیت‌هاب دانلود کنید.',
      tab_android: 'اندروید',
      tab_windows: 'ویندوز',
      tab_linux: 'لینوکس',
      gh_live: 'متصل به GitHub Releases — همیشه آخرین نسخه',
      gh_all: 'مشاهده صفحه ریلیز ←',
      feat_h: 'امکاناتی که واقعاً به کار می‌آیند',
      feat_p: 'بدون شلوغی و پیچیدگی — همه‌چیز برای اتصال سریع و راحت آماده است.',
      c1_t: 'همه کانفیگ‌های جدید و قدیمی',
      c1_p: 'هسته جهانی Xray-Core + پروتوکل پرسرعت Turbo SSH و ایمپورت مستقیم npvt-ssh:// بدون خطا.',
      c2_t: 'افزودن با یک کلیک + QR از گالری',
      c2_p: 'لینک کانفیگ یا ساب را کپی کنید و بزنید روی Paste — خودش تشخیص می‌دهد و بدون پرسیدن اسم اضافه می‌کند.',
      c3_t: 'تست سرعت واقعی و انتخاب سریع‌ترین',
      c3_p: 'تست سرعت دقیق کلادفلر و پیدا کردن خودکار سریع‌ترین سرور بین تمام کانفیگ‌ها تنها با یک کلیک.',
      c4_t: 'آپدیت خودکار ساب + نمایش حجم',
      c4_p: 'به‌روزرسانی خودکار لینک‌های اشتراک، نمایش حجم و روزهای باقی‌مانده و اتصال مجدد خودکار هنگام قطع نت.',
      guide_h: 'نصب و استفاده در ۳۰ ثانیه',
      st1_t: 'دانلود کنید',
      st1_p: 'از کادر بالا نسخه دستگاه خود را دانلود و نصب کنید.',
      st2_t: 'کانفیگ را اضافه کنید',
      st2_p: 'روی Add Config بزنید و Paste from clipboard یا QR code را انتخاب کنید.',
      st3_t: 'وصل شوید',
      st3_p: 'دکمه بزرگ Connect را بزنید و تمام!',
      ft_text: 'Xenet · رایگان و متن‌باز برای اندروید، ویندوز و لینوکس',
      ft_ch: 'کانال تلگرام',
      ft_bot: 'ربات',
      ft_sup: 'پشتیبانی',
      ver_pill: (tag) => `نسخه ${tag} · جدیدترین نسخه رسمی`,
      detected: 'پیشنهاد برای دستگاه شما',
      choose_os: 'نسخه رسمی از گیت‌هاب',
      copied: 'دستور نصب لینوکس کپی شد!',
      os: {
        android: {
          req: 'اندروید ۷.۰ به بالا · مناسب همه گوشی‌ها',
          btn: 'دانلود مستقیم برای اندروید (Universal APK)',
          help: 'فایل APK را باز کنید و نصب نمایید. روی نسخه قبلی هم بدون پاک شدن کانفیگ‌ها آپدیت می‌شود.',
        },
        windows: {
          req: 'ویندوز ۱۰ و ۱۱ · ۶۴ بیتی (x64)',
          btn: 'دانلود مستقیم برای ویندوز (.zip)',
          help: 'فایل ZIP را استخراج و Xenet.exe را اجرا کنید. شامل Xray-Core، حالت TUN Mode و System Tray.',
        },
        linux: {
          req: 'اوبونتو، دبیان، آرچ و فدورا · ۶۴ بیتی',
          btn: 'دانلود مستقیم برای لینوکس (.deb)',
          help: 'روی اوبونتو و دبیان با یک دستور نصب می‌شود؛ نسخه پرتابل .tar.gz هم برای سایر توزیع‌ها آماده است.',
        },
      },
      tar_label: 'نسخه پرتابل (.tar.gz)',
      copy_cmd: 'کپی دستور نصب .deb',
    },
    en: {
      title: 'Xenet — Free, Fast VPN Client for Android, Windows & Linux',
      nav_tg: 'Telegram',
      hero_line1: 'Download',
      hero_desc: 'Fast, clean, free, and ad-free. Choose your platform and download directly from GitHub.',
      tab_android: 'Android',
      tab_windows: 'Windows',
      tab_linux: 'Linux',
      gh_live: 'Synced with GitHub Releases — always the latest build',
      gh_all: 'View release notes →',
      feat_h: 'Features that actually matter',
      feat_p: 'Zero clutter — everything engineered for fast, reliable daily connections.',
      c1_t: 'Every modern & legacy config',
      c1_p: 'Universal Xray-Core + Turbo SSH tunnel and direct npvt-ssh:// import out of the box.',
      c2_t: '1-Tap Smart Paste + QR Gallery',
      c2_p: 'Copy any config or subscription URL and tap Paste — auto-detected and auto-named instantly.',
      c3_t: 'Real Speed Test & Smart Connect',
      c3_p: 'Accurate Cloudflare speed test and automatic fastest-server selection in one tap.',
      c4_t: 'Auto-Updating Subs & Quota Bars',
      c4_p: 'Automatic background subscription updates, live data/expiry bars, and smart auto-reconnect.',
      guide_h: 'Up and running in 30 seconds',
      st1_t: 'Download',
      st1_p: 'Pick your platform above and install the official build.',
      st2_t: 'Add a config',
      st2_p: 'Tap Add Config and choose Paste from clipboard or QR code.',
      st3_t: 'Connect',
      st3_p: 'Hit the big Connect button and you are good to go!',
      ft_text: 'Xenet · Free & open-source for Android, Windows & Linux',
      ft_ch: 'Channel',
      ft_bot: 'Bot',
      ft_sup: 'Support',
      ver_pill: (tag) => `Version ${tag} · Latest Official Release`,
      detected: 'Recommended for your device',
      choose_os: 'Official GitHub Release',
      copied: 'Linux install command copied!',
      os: {
        android: {
          req: 'Android 7.0+ · Works on all phones',
          btn: 'Download for Android (Universal APK)',
          help: 'Open the APK to install. Updates cleanly in place over previous versions.',
        },
        windows: {
          req: 'Windows 10 & 11 · 64-bit (x64)',
          btn: 'Download for Windows (.zip)',
          help: 'Extract the ZIP and run Xenet.exe. Includes bundled Xray-Core, TUN Mode & System Tray.',
        },
        linux: {
          req: 'Ubuntu, Debian, Arch, Fedora · 64-bit',
          btn: 'Download for Linux (.deb)',
          help: 'Install on Ubuntu/Debian in one command, or grab the portable .tar.gz archive below.',
        },
      },
      tar_label: 'Portable (.tar.gz)',
      copy_cmd: 'Copy .deb install command',
    },
  };

  let lang = localStorage.getItem('xenet-lang') || 'fa';
  let theme = localStorage.getItem('xenet-theme') || 'dark';
  let tag = FALLBACK_TAG;
  let ver = FALLBACK_VER;
  let links = makeFallback(FALLBACK_TAG, FALLBACK_VER);
  let toastTimer = null;

  const $ = (id) => document.getElementById(id);

  function makeFallback(t, v) {
    const base = `https://github.com/${REPO}/releases/download/${t}`;
    return {
      releaseUrl: `https://github.com/${REPO}/releases/tag/${t}`,
      androidUni: { url: `${base}/Xenet-${v}-universal.apk`, size: '' },
      androidArm64: { url: `${base}/Xenet-${v}-arm64-v8a.apk`, size: '' },
      androidArmv7: { url: `${base}/Xenet-${v}-armeabi-v7a.apk`, size: '' },
      windowsZip: { url: `${base}/Xenet-${v}-windows-amd64.zip`, size: '' },
      linuxDeb: { url: `${base}/Xenet-${v}-linux-amd64.deb`, size: '' },
      linuxTar: { url: `${base}/Xenet-${v}-linux-amd64.tar.gz`, size: '' },
      shaAndroid: `${base}/SHA256SUMS.txt`,
      shaDesktop: `${base}/DESKTOP-SHA256SUMS.txt`,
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

  const detectedOS = detectOS();
  let activeOS = detectedOS;

  function formatSize(bytes) {
    if (!bytes || bytes <= 0) return '';
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }

  function showToast(msg) {
    const el = $('toast');
    el.textContent = msg;
    el.hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { el.hidden = true; }, 2500);
  }

  function renderStage(animate) {
    const stage = $('dl-stage');
    const fill = () => {
      const dict = T[lang];
      const osInfo = dict.os[activeOS];
      $('dl-os-badge').textContent = activeOS === detectedOS ? dict.detected : dict.choose_os;
      $('dl-os-req').textContent = osInfo.req;
      $('dl-main-label').textContent = osInfo.btn;
      $('dl-help').textContent = osInfo.help;

      const btn = $('dl-main-btn');
      const sizeEl = $('dl-main-size');
      const extras = $('dl-extras');
      extras.innerHTML = '';

      if (activeOS === 'android') {
        btn.href = links.androidUni.url;
        sizeEl.textContent = links.androidUni.size;
        extras.innerHTML = `
          <a class="extra-pill" href="${links.androidArm64.url}">ARM64 (64-bit)</a>
          <a class="extra-pill" href="${links.androidArmv7.url}">ARMv7 (32-bit)</a>
          <a class="extra-pill" href="${links.shaAndroid}" target="_blank" rel="noopener">SHA-256</a>
        `;
      } else if (activeOS === 'windows') {
        btn.href = links.windowsZip.url;
        sizeEl.textContent = links.windowsZip.size;
        extras.innerHTML = `
          <a class="extra-pill" href="${links.shaDesktop}" target="_blank" rel="noopener">SHA-256</a>
        `;
      } else {
        btn.href = links.linuxDeb.url;
        sizeEl.textContent = links.linuxDeb.size;
        extras.innerHTML = `
          <a class="extra-pill" href="${links.linuxTar.url}">${dict.tar_label}</a>
          <button type="button" class="extra-pill" id="btn-copy-deb">${dict.copy_cmd}</button>
          <a class="extra-pill" href="${links.shaDesktop}" target="_blank" rel="noopener">SHA-256</a>
        `;
        const copyBtn = $('btn-copy-deb');
        if (copyBtn) {
          copyBtn.addEventListener('click', async () => {
            const cmd = `sudo apt install ./Xenet-${ver}-linux-amd64.deb`;
            try { await navigator.clipboard.writeText(cmd); showToast(dict.copied); }
            catch (_) { showToast(cmd); }
          });
        }
      }

      document.querySelectorAll('.os-tab').forEach((tab) => {
        const on = tab.dataset.os === activeOS;
        tab.classList.toggle('active', on);
        tab.setAttribute('aria-selected', on ? 'true' : 'false');
      });
      ['android', 'windows', 'linux'].forEach((os) => {
        const d = $(`dot-${os}`);
        if (d) d.hidden = os !== detectedOS;
      });
    };

    if (animate) {
      stage.classList.add('switching');
      setTimeout(() => { fill(); stage.classList.remove('switching'); }, 150);
    } else {
      fill();
    }
  }

  function applyTheme(t) {
    theme = t === 'light' ? 'light' : 'dark';
    document.documentElement.setAttribute('data-theme', theme);
    localStorage.setItem('xenet-theme', theme);
    $('ic-sun').hidden = theme === 'light';
    $('ic-moon').hidden = theme !== 'light';
  }

  function applyLang(next) {
    lang = next === 'en' ? 'en' : 'fa';
    localStorage.setItem('xenet-lang', lang);
    document.documentElement.lang = lang;
    document.documentElement.dir = lang === 'fa' ? 'rtl' : 'ltr';
    document.title = T[lang].title;
    $('btn-lang').textContent = lang === 'fa' ? 'EN' : 'فارسی';
    $('ver-pill-text').textContent = T[lang].ver_pill(tag);
    $('ver-pill').href = links.releaseUrl;
    $('link-all-releases').href = links.releaseUrl;

    document.querySelectorAll('[data-i18n]').forEach((el) => {
      const k = el.getAttribute('data-i18n');
      if (T[lang][k]) el.textContent = T[lang][k];
    });
    renderStage(false);
  }

  async function syncRelease() {
    try {
      const res = await fetch(`https://api.github.com/repos/${REPO}/releases/latest`, {
        headers: { Accept: 'application/vnd.github+json' },
      });
      if (!res.ok) return;
      const data = await res.json();
      if (!data || !data.tag_name) return;

      tag = data.tag_name;
      ver = tag.replace(/^v/i, '');
      links = makeFallback(tag, ver);
      if (data.html_url) links.releaseUrl = data.html_url;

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

      const sa = find(/^SHA256SUMS\.txt$/i);
      if (sa && sa.browser_download_url) links.shaAndroid = sa.browser_download_url;
      const sd = find(/^DESKTOP-SHA256SUMS\.txt$/i);
      if (sd && sd.browser_download_url) links.shaDesktop = sd.browser_download_url;

      $('ver-pill-text').textContent = T[lang].ver_pill(tag);
      $('ver-pill').href = links.releaseUrl;
      $('link-all-releases').href = links.releaseUrl;
      renderStage(false);
    } catch (_) {}
  }

  // Lightweight 60fps Animated Living Network Canvas
  function initCanvas() {
    if (window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    const canvas = $('net-canvas');
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    let w = 0, h = 0;
    const nodes = [];
    const COUNT = window.innerWidth < 700 ? 22 : 38;

    function resize() {
      w = canvas.width = window.innerWidth;
      h = canvas.height = window.innerHeight;
    }
    resize();
    window.addEventListener('resize', resize);

    for (let i = 0; i < COUNT; i++) {
      nodes.push({
        x: Math.random() * w,
        y: Math.random() * h,
        vx: (Math.random() - 0.5) * 0.45,
        vy: (Math.random() - 0.5) * 0.45,
        r: 1.4 + Math.random() * 1.4,
      });
    }

    function frame() {
      if (!document.hidden) {
        ctx.clearRect(0, 0, w, h);
        const rgb = theme === 'light' ? '15, 138, 88' : '52, 211, 153';
        for (let i = 0; i < nodes.length; i++) {
          const n = nodes[i];
          n.x += n.vx; n.y += n.vy;
          if (n.x < 0 || n.x > w) n.vx *= -1;
          if (n.y < 0 || n.y > h) n.vy *= -1;

          ctx.beginPath();
          ctx.arc(n.x, n.y, n.r, 0, Math.PI * 2);
          ctx.fillStyle = `rgba(${rgb}, 0.55)`;
          ctx.fill();

          for (let j = i + 1; j < nodes.length; j++) {
            const m = nodes[j];
            const dx = n.x - m.x, dy = n.y - m.y;
            const d = Math.hypot(dx, dy);
            if (d < 135) {
              ctx.beginPath();
              ctx.moveTo(n.x, n.y);
              ctx.lineTo(m.x, m.y);
              ctx.strokeStyle = `rgba(${rgb}, ${(1 - d / 135) * 0.22})`;
              ctx.lineWidth = 1;
              ctx.stroke();
            }
          }
        }
      }
      requestAnimationFrame(frame);
    }
    requestAnimationFrame(frame);
  }

  function initReveal() {
    if (!('IntersectionObserver' in window)) return;
    const els = document.querySelectorAll('.reveal');
    els.forEach((el) => el.classList.add('anim'));
    const obs = new IntersectionObserver((entries) => {
      entries.forEach((e) => {
        if (e.isIntersecting) { e.target.classList.add('in'); obs.unobserve(e.target); }
      });
    }, { threshold: 0.1 });
    els.forEach((el) => obs.observe(el));
  }

  document.querySelectorAll('.os-tab').forEach((tab) => {
    tab.addEventListener('click', () => {
      if (tab.dataset.os === activeOS) return;
      activeOS = tab.dataset.os;
      renderStage(true);
    });
  });

  $('btn-lang').addEventListener('click', () => applyLang(lang === 'fa' ? 'en' : 'fa'));
  $('btn-theme').addEventListener('click', () => applyTheme(theme === 'dark' ? 'light' : 'dark'));

  applyTheme(theme);
  applyLang(lang);
  initCanvas();
  initReveal();
  syncRelease();
})();

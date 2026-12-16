(() => {
  const REPO = 'AMIRspel/Xenet';
  const FALLBACK_TAG = 'v1.3';
  const FALLBACK_VER = '1.3';

  const I18N = {
    fa: {
      title: 'Xenet — کلاینت مدرن و پرسرعت VPN برای اندروید، ویندوز و لینوکس',
      nav_download: 'دانلود',
      nav_features: 'امکانات',
      nav_guide: 'راهنما',
      nav_faq: 'سوالات متداول',
      hero_t1: 'اینترنت آزاد،',
      hero_t2: 'سریع و بی‌دردسر',
      hero_t3: 'روی همه دستگاه‌ها',
      hero_sub: 'کلاینت مدرن، سبک و متن‌باز با هسته جهانی Xray-Core و Turbo SSH. بدون تبلیغ، بدون پیچیدگی — لینک کانفیگ یا سابسکریپشن را اضافه کنید و با یک کلیک وصل شوید.',
      hero_all_platforms: 'همه نسخه‌ها',
      m_platforms: 'پلتفرم (اندروید، ویندوز، لینوکس)',
      m_free: 'رایگان، متن‌باز و بدون تبلیغ',
      m_proto: 'پشتیبانی همه پروتوکل‌ها',
      demo_tip: 'برای تست انیمیشن روی دکمه اتصال کلیک کنید',
      dl_kicker: 'دانلود مستقیم و امن',
      dl_heading: 'نسخه مناسب دستگاه خود را انتخاب کنید',
      dl_sub: 'همه لینک‌ها مستقیم به آخرین ریلیز رسمی GitHub متصل هستند و با هر آپدیت به‌صورت خودکار به‌روز می‌شوند.',
      os_android: 'اندروید (Android)',
      req_android: 'اندروید ۷.۰ به بالا',
      desc_android: 'نسخه Universal روی همه گوشی‌ها نصب می‌شود و به‌راحتی روی نسخه‌های قبلی آپدیت می‌گردد.',
      b_and_1: 'کاشی سریع نوتیفیکیشن (Quick Tile)',
      b_and_2: 'اسکنر QR با دوربین و انتخاب از گالری',
      b_and_3: 'تفکیک برنامه‌ها (App Routing)',
      btn_android_uni: 'دانلود APK (همه گوشی‌ها)',
      os_windows: 'ویندوز (Windows)',
      req_windows: 'ویندوز ۱۰ و ۱۱ · ۶۴ بیتی',
      desc_windows: 'پکیج آماده بدون نیاز به نصب — فایل ZIP را استخراج کنید و Xenet.exe را اجرا نمایید.',
      b_win_1: 'حالت TUN Mode (با Wintun) و System Proxy',
      b_win_2: 'آیکون اختصاصی کنار ساعت (System Tray)',
      b_win_3: 'کلیدهای میانبر حتی در کیبورد فارسی',
      btn_windows: 'دانلود نسخه ویندوز (.zip)',
      tip_windows: 'شامل Xray-Core v26.6.27 + Wintun.dll',
      os_linux: 'لینوکس (Linux)',
      req_linux: 'اوبونتو، دبیان، آرچ، فدورا',
      desc_linux: 'نصب سریع با پکیج .deb یا نسخه پرتابل .tar.gz همراه با فعال‌سازی تک‌کلیکی TUN.',
      b_lin_1: 'تنظیم یک‌باره دسترسی TUN با Polkit',
      b_lin_2: 'آیکون System Tray و منوی دسکتاپ',
      b_lin_3: 'اسکن QR مستقیم از فایل تصویر',
      btn_linux_deb: 'دانلود پکیج (.deb)',
      btn_linux_tar: 'نسخه پرتابل (.tar.gz)',
      copy_deb_cmd: 'کپی دستور نصب',
      your_device: 'دستگاه شما',
      sync_note: 'متصل به GitHub Releases · بررسی اصالت با SHA-256',
      link_release: 'تغییرات این نسخه',
      feat_kicker: 'امکانات حرفه‌ای',
      feat_heading: 'طراحی‌شده برای سرعت و سادگی واقعی',
      feat_sub: 'هر چیزی که برای اتصال پایدار در شرایط سخت اینترنت نیاز دارید، بدون شلوغی اضافه.',
      f1_t: 'هسته جهانی Xray-Core + پروتوکل Turbo SSH',
      f1_d: 'پشتیبانی هم‌زمان از جدیدترین کانفیگ‌های ۲۰۲۶ (VLESS Encryption، XHTTP، Reality) و کانفیگ‌های قدیمی (HTTPUpgrade و WS بدون TLS)، به همراه تونل دوکاناله SSH و ایمپورت مستقیم لینک‌های npvt-ssh://.',
      f3_t: 'افزودن هوشمند + QR از گالری',
      f3_d: 'تشخیص خودکار هر کانفیگ یا لینک ساب با یک کلیک از کلیپ‌بورد (با نام‌گذاری خودکار) + اسکنر مدرن QR با دوربین و انتخاب عکس از گالری.',
      f4_t: 'مدیریت و آپدیت خودکار ساب',
      f4_d: 'به‌روزرسانی خودکار سابسکریپشن‌ها هر ۸ ساعت (قابل تنظیم)، نمایش نوار حجم مصرفی و زمان باقی‌مانده هر اشتراک.',
      f5_t: 'تست سرعت واقعی کلادفلر + انتخاب هوشمند سریع‌ترین سرور',
      f5_d: 'به‌جای پینگ‌های تقلبی، تاخیر واقعی و سرعت دانلود هر سرور را می‌سنجد و با یک کلیک شما را به سریع‌ترین کانفیگ وصل می‌کند. همچنین هنگام قطع اینترنت یا تماس تلفنی اتصال را هوشمند مدیریت و دوباره وصل می‌کند.',
      guide_kicker: 'شروع سریع',
      guide_heading: 'در ۳ قدم ساده وصل شوید',
      s1_t: 'دانلود و نصب',
      s1_d: 'نسخه مناسب دستگاه خود را از بخش بالا دانلود کنید. در اندروید فایل APK را نصب و در ویندوز فایل ZIP را استخراج کنید.',
      s2_t: 'افزودن کانفیگ یا لینک ساب',
      s2_d: 'کانفیگ یا لینک سابسکریپشن خود را کپی کنید، وارد برنامه شوید، روی Add Config و سپس Paste from clipboard بزنید.',
      s3_t: 'اتصال با یک کلیک',
      s3_d: 'دکمه Connect را بزنید (یا با آیکون ⚡ سریع‌ترین سرور را خودکار پیدا کنید) و از اتصال پرسرعت لذت ببرید.',
      faq_kicker: 'راهنمایی سریع',
      faq_heading: 'سوالات متداول',
      q1: 'کدام فایل اندروید را باید دانلود کنم؟',
      a1: 'اگر مطمئن نیستید، همیشه نسخه «دانلود APK (همه گوشی‌ها)» یا همان Universal را دانلود کنید؛ روی تمامی گوشی‌های اندرویدی بدون مشکل نصب می‌شود.',
      q2: 'تفاوت System Proxy و TUN Mode در ویندوز و لینوکس چیست؟',
      a2: 'حالت System Proxy بدون نیاز به دسترسی ادمین کار می‌کند و مرورگرها و بیشتر برنامه‌ها را پوشش می‌دهد. حالت TUN Mode کل ترافیک سیستم (بازی‌ها، ترمینال و همه برنامه‌ها) را از VPN عبور می‌دهد.',
      q3: 'وقتی نسخه جدید منتشر شود باید نسخه قبلی را پاک کنم؟',
      a3: 'خیر! تمام نسخه‌های جدید اندروید با امضای یکسان منتشر می‌شوند و بدون پاک شدن کانفیگ‌ها مستقیم روی نسخه قبلی آپدیت می‌شوند. از بخش Settings → Check for Updates هم می‌توانید همیشه آپدیت‌ها را چک کنید.',
      q4: 'آیا Xenet کانفیگ رایگان داخل برنامه دارد؟',
      a4: 'Xenet یک کلاینت متن‌باز است و می‌توانید کانفیگ‌ها یا لینک سابسکریپشن اختصاصی خود (VLESS، VMess، Trojan، Shadowsocks، SSH و npvt-ssh) را به‌راحتی به آن اضافه کنید.',
      footer_copy: 'کلاینت رایگان و متن‌باز VPN برای اندروید، ویندوز و لینوکس',
      ft_channel: 'کانال تلگرام',
      ft_bot: 'ربات تلگرام',
      ft_support: 'پشتیبانی',
      copied: 'دستور نصب لینوکس کپی شد!',
      badge: (v) => `نسخه جدید ${v} منتشر شد`,
      smart: {
        android: { btn: 'دانلود مستقیم برای اندروید', hint: 'پیشنهاد خودکار برای گوشی شما (Universal APK) · فایل رسمی از GitHub' },
        windows: { btn: 'دانلود مستقیم برای ویندوز (۶۴ بیتی)', hint: 'پیشنهاد خودکار برای سیستم شما · شامل Xray-Core و TUN Mode' },
        linux: { btn: 'دانلود مستقیم برای لینوکس (.deb)', hint: 'پیشنهاد خودکار برای لینوکس · نسخه پرتابل .tar.gz نیز موجود است' },
        other: { btn: 'دانلود آخرین نسخه Xenet', hint: 'موجود برای اندروید، ویندوز و لینوکس از GitHub Releases' },
      },
    },
    en: {
      title: 'Xenet — Modern, High-Speed VPN Client for Android, Windows & Linux',
      nav_download: 'Download',
      nav_features: 'Features',
      nav_guide: 'Guide',
      nav_faq: 'FAQ',
      hero_t1: 'Open internet,',
      hero_t2: 'fast & effortless',
      hero_t3: 'on every device',
      hero_sub: 'Modern, lightweight, open-source VPN client powered by Universal Xray-Core and Turbo SSH. No ads, no clutter — paste a config or subscription and connect in one tap.',
      hero_all_platforms: 'All platforms',
      m_platforms: 'Platforms (Android, Windows, Linux)',
      m_free: 'Free, open-source & ad-free',
      m_proto: 'All modern & legacy protocols',
      demo_tip: 'Click the power dial to preview the animation',
      dl_kicker: 'Direct & Verified Downloads',
      dl_heading: 'Choose your platform',
      dl_sub: 'Every button connects directly to the latest official GitHub Release and updates automatically.',
      os_android: 'Android',
      req_android: 'Android 7.0+',
      desc_android: 'Universal APK installs on every Android phone and updates smoothly over previous versions.',
      b_and_1: 'Quick Settings Tile in notification shade',
      b_and_2: 'Modern QR scanner with camera & gallery import',
      b_and_3: 'Per-app VPN routing (App Routing)',
      btn_android_uni: 'Download APK (Universal)',
      os_windows: 'Windows',
      req_windows: 'Windows 10 / 11 · 64-bit',
      desc_windows: 'Ready-to-run archive with no installer needed — extract the ZIP and launch Xenet.exe.',
      b_win_1: 'Full TUN Mode (Wintun) & System Proxy',
      b_win_2: 'Native System Tray control next to the clock',
      b_win_3: 'Global keyboard shortcuts in any layout',
      btn_windows: 'Download for Windows (.zip)',
      tip_windows: 'Includes Xray-Core v26.6.27 + Wintun.dll',
      os_linux: 'Linux',
      req_linux: 'Ubuntu, Debian, Arch, Fedora',
      desc_linux: 'Install via .deb package or run the portable .tar.gz archive with one-click TUN setup.',
      b_lin_1: 'One-time Polkit TUN permission setup',
      b_lin_2: 'Native System Tray & desktop menu entry',
      b_lin_3: 'Scan QR codes directly from image files',
      btn_linux_deb: 'Download Package (.deb)',
      btn_linux_tar: 'Portable (.tar.gz)',
      copy_deb_cmd: 'Copy install command',
      your_device: 'Your device',
      sync_note: 'Live-synced with GitHub Releases · Verified via SHA-256',
      link_release: 'Release notes',
      feat_kicker: 'Built for Speed',
      feat_heading: 'Everything you need, zero clutter',
      feat_sub: 'Engineered for high compatibility, real throughput, and reliable daily connections.',
      f1_t: 'Universal Xray-Core + Turbo SSH',
      f1_d: 'Supports both latest 2026 configs (VLESS Encryption, XHTTP, Reality) and legacy configs (non-TLS HTTPUpgrade & WS), plus dual-session Turbo SSH and direct npvt-ssh:// import.',
      f3_t: 'Smart 1-Tap Paste & QR Gallery',
      f3_d: 'Auto-detects any config or subscription link from clipboard (auto-named!) plus a redesigned QR scanner with camera & gallery image support.',
      f4_t: 'Auto-Updating Subscriptions',
      f4_d: 'Automatically refreshes subscription links every 8 hours (configurable) with visual data quota and expiry bars.',
      f5_t: 'Cloudflare Speed Test + Smart Auto-Connect',
      f5_d: 'Measures real proxy latency and download speed instead of fake pings, automatically selects the fastest server in 1 tap, and recovers cleanly after network drops.',
      guide_kicker: 'Quick Start',
      guide_heading: 'Connect in 3 simple steps',
      s1_t: 'Download & Install',
      s1_d: 'Download the build for your device above. Open the APK on Android or extract the ZIP on Windows.',
      s2_t: 'Add Config or Subscription',
      s2_d: 'Copy your config or subscription URL, open Xenet, tap Add Config, and choose Paste from clipboard.',
      s3_t: 'Connect in 1 Tap',
      s3_d: 'Tap Connect (or ⚡ to auto-pick the fastest server) and enjoy fast, stable internet access.',
      faq_kicker: 'Quick Answers',
      faq_heading: 'Frequently Asked Questions',
      q1: 'Which Android APK should I download?',
      a1: 'If you are unsure, always pick "Download APK (Universal)" — it works smoothly on all 32-bit and 64-bit Android devices.',
      q2: 'What is the difference between System Proxy and TUN Mode?',
      a2: 'System Proxy needs no admin privileges and covers browsers and most apps. TUN Mode creates a virtual network interface that routes all device traffic (games, CLI tools, and every app).',
      q3: 'Do I need to uninstall the old version before updating?',
      a3: 'No! All official Android releases share the same signing certificate and update cleanly in place while keeping your configs. You can also check updates anytime in Settings → Check for Updates.',
      q4: 'Does Xenet come with built-in free servers?',
      a4: 'Xenet is an open-source client. Simply import your own VLESS, VMess, Trojan, Shadowsocks, SSH, npvt-ssh, or subscription links.',
      footer_copy: 'Free, open-source VPN client for Android, Windows & Linux',
      ft_channel: 'Telegram Channel',
      ft_bot: 'Telegram Bot',
      ft_support: 'Support',
      copied: 'Linux install command copied!',
      badge: (v) => `New Release ${v} Available`,
      smart: {
        android: { btn: 'Download for Android', hint: 'Auto-detected for your phone (Universal APK) · Official GitHub Release' },
        windows: { btn: 'Download for Windows (x64)', hint: 'Auto-detected for your PC · Bundled Xray-Core & TUN Mode' },
        linux: { btn: 'Download for Linux (.deb)', hint: 'Auto-detected for Linux · Portable .tar.gz also available below' },
        other: { btn: 'Download Latest Xenet', hint: 'Available for Android, Windows & Linux via GitHub Releases' },
      },
    },
  };

  let lang = localStorage.getItem('xenet-lang') || 'fa';
  let theme = localStorage.getItem('xenet-theme') || 'dark';
  let releaseTag = FALLBACK_TAG;
  let releaseVer = FALLBACK_VER;
  let links = buildFallbackLinks(FALLBACK_TAG, FALLBACK_VER);
  let demoConnected = true;
  let toastTimer = null;

  const $ = (id) => document.getElementById(id);

  function buildFallbackLinks(tag, ver) {
    const base = `https://github.com/${REPO}/releases/download/${tag}`;
    return {
      releaseUrl: `https://github.com/${REPO}/releases/tag/${tag}`,
      androidUni: { url: `${base}/Xenet-${ver}-universal.apk`, size: '' },
      androidArm64: { url: `${base}/Xenet-${ver}-arm64-v8a.apk`, size: '' },
      androidArmv7: { url: `${base}/Xenet-${ver}-armeabi-v7a.apk`, size: '' },
      windowsZip: { url: `${base}/Xenet-${ver}-windows-amd64.zip`, size: '' },
      linuxDeb: { url: `${base}/Xenet-${ver}-linux-amd64.deb`, size: '' },
      linuxTar: { url: `${base}/Xenet-${ver}-linux-amd64.tar.gz`, size: '' },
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
    return 'other';
  }

  const userOS = detectOS();

  function formatSize(bytes) {
    if (!bytes || bytes <= 0) return '';
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }

  function showToast(msg) {
    const t = $('site-toast');
    t.textContent = msg;
    t.hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { t.hidden = true; }, 2600);
  }

  function buildDialTicks() {
    const g = $('dial-ticks');
    if (!g) return;
    const ns = 'http://www.w3.org/2000/svg';
    for (let i = 0; i < 60; i++) {
      const major = i % 5 === 0;
      const rad = ((i * 6 - 90) * Math.PI) / 180;
      const r1 = major ? 93 : 96;
      const r2 = 99;
      const line = document.createElementNS(ns, 'line');
      line.setAttribute('x1', (120 + r1 * Math.cos(rad)).toFixed(1));
      line.setAttribute('y1', (120 + r1 * Math.sin(rad)).toFixed(1));
      line.setAttribute('x2', (120 + r2 * Math.cos(rad)).toFixed(1));
      line.setAttribute('y2', (120 + r2 * Math.sin(rad)).toFixed(1));
      line.setAttribute('stroke', 'currentColor');
      line.setAttribute('stroke-opacity', major ? '0.42' : '0.18');
      line.setAttribute('stroke-width', major ? '1.3' : '1');
      line.setAttribute('stroke-linecap', 'round');
      g.appendChild(line);
    }
  }

  function renderDemo() {
    const dial = $('demo-dial');
    dial.classList.toggle('connected', demoConnected);
    $('demo-btn-text').textContent = demoConnected ? 'Stop' : 'Connect';
    $('demo-state-title').textContent = demoConnected ? "You're connected" : 'Ready to connect';
    $('demo-state-pill').style.opacity = demoConnected ? '1' : '0.35';
    $('demo-speed').textContent = demoConnected ? '142 Mbps · 38 ms' : 'Standby · Tap dial';
  }

  function applyTheme(t) {
    theme = t === 'light' ? 'light' : 'dark';
    document.documentElement.setAttribute('data-theme', theme);
    localStorage.setItem('xenet-theme', theme);
    $('ic-sun').hidden = theme === 'light';
    $('ic-moon').hidden = theme !== 'light';
  }

  function applyLinks() {
    $('badge-text').textContent = I18N[lang].badge(releaseTag);
    $('card-ver').textContent = releaseTag;
    $('release-badge').href = links.releaseUrl;
    $('link-release-page').href = links.releaseUrl;

    $('dl-android-uni').href = links.androidUni.url;
    $('size-android-uni').textContent = links.androidUni.size ? `(${links.androidUni.size})` : '';
    $('dl-android-arm64').href = links.androidArm64.url;
    $('dl-android-armv7').href = links.androidArmv7.url;

    $('dl-windows-zip').href = links.windowsZip.url;
    $('size-windows-zip').textContent = links.windowsZip.size ? `(${links.windowsZip.size})` : '';

    $('dl-linux-deb').href = links.linuxDeb.url;
    $('size-linux-deb').textContent = links.linuxDeb.size ? `(${links.linuxDeb.size})` : '';
    $('dl-linux-tar').href = links.linuxTar.url;

    $('link-sha-android').href = links.shaAndroid;
    $('link-sha-desktop').href = links.shaDesktop;

    ['android', 'windows', 'linux'].forEach((os) => {
      const card = $(`card-${os}`);
      const rec = $(`rec-${os}`);
      if (card) card.classList.toggle('highlighted', userOS === os);
      if (rec) rec.hidden = userOS !== os;
    });

    const smartInfo = I18N[lang].smart[userOS] || I18N[lang].smart.other;
    $('smart-dl-label').textContent = smartInfo.btn;
    $('smart-dl-hint').textContent = smartInfo.hint;

    const smartBtn = $('smart-dl-btn');
    if (userOS === 'android') smartBtn.href = links.androidUni.url;
    else if (userOS === 'windows') smartBtn.href = links.windowsZip.url;
    else if (userOS === 'linux') smartBtn.href = links.linuxDeb.url;
    else smartBtn.href = '#download';
  }

  function applyLang(nextLang) {
    lang = nextLang === 'en' ? 'en' : 'fa';
    localStorage.setItem('xenet-lang', lang);
    document.documentElement.lang = lang;
    document.documentElement.dir = lang === 'fa' ? 'rtl' : 'ltr';
    document.title = I18N[lang].title;
    $('btn-lang').textContent = lang === 'fa' ? 'EN' : 'فارسی';

    document.querySelectorAll('[data-i18n]').forEach((el) => {
      const key = el.getAttribute('data-i18n');
      if (I18N[lang][key]) el.textContent = I18N[lang][key];
    });
    applyLinks();
  }

  async function syncLatestRelease() {
    try {
      const res = await fetch(`https://api.github.com/repos/${REPO}/releases/latest`, {
        headers: { Accept: 'application/vnd.github+json' },
      });
      if (!res.ok) return;
      const data = await res.json();
      if (!data || !data.tag_name) return;

      releaseTag = data.tag_name;
      releaseVer = releaseTag.replace(/^v/i, '');
      links = buildFallbackLinks(releaseTag, releaseVer);
      if (data.html_url) links.releaseUrl = data.html_url;

      const assets = Array.isArray(data.assets) ? data.assets : [];
      const find = (re) => assets.find((a) => a && a.name && re.test(a.name));
      const mapAsset = (key, re) => {
        const a = find(re);
        if (a && a.browser_download_url) {
          links[key] = { url: a.browser_download_url, size: formatSize(a.size) };
        }
      };

      mapAsset('androidUni', /universal\.apk$/i);
      mapAsset('androidArm64', /arm64-v8a\.apk$/i);
      mapAsset('androidArmv7', /armeabi-v7a\.apk$/i);
      mapAsset('windowsZip', /windows.*\.zip$/i);
      mapAsset('linuxDeb', /linux.*\.deb$/i);
      mapAsset('linuxTar', /linux.*\.tar\.gz$/i);

      const shaA = find(/^SHA256SUMS\.txt$/i);
      if (shaA && shaA.browser_download_url) links.shaAndroid = shaA.browser_download_url;
      const shaD = find(/^DESKTOP-SHA256SUMS\.txt$/i);
      if (shaD && shaD.browser_download_url) links.shaDesktop = shaD.browser_download_url;

      applyLinks();
    } catch (_) {}
  }

  function initReveal() {
    if (!('IntersectionObserver' in window)) return;
    const els = document.querySelectorAll('.reveal');
    els.forEach((el) => el.classList.add('will-animate'));
    const obs = new IntersectionObserver((entries) => {
      entries.forEach((e) => {
        if (e.isIntersecting) {
          e.target.classList.add('shown');
          obs.unobserve(e.target);
        }
      });
    }, { threshold: 0.08 });
    els.forEach((el) => obs.observe(el));
  }

  $('btn-lang').addEventListener('click', () => applyLang(lang === 'fa' ? 'en' : 'fa'));
  $('btn-theme').addEventListener('click', () => applyTheme(theme === 'dark' ? 'light' : 'dark'));
  $('demo-dial').addEventListener('click', () => { demoConnected = !demoConnected; renderDemo(); });
  $('btn-copy-deb').addEventListener('click', async () => {
    const cmd = `sudo apt install ./Xenet-${releaseVer}-linux-amd64.deb`;
    try {
      await navigator.clipboard.writeText(cmd);
      showToast(I18N[lang].copied);
    } catch (_) {
      showToast(cmd);
    }
  });

  buildDialTicks();
  renderDemo();
  applyTheme(theme);
  applyLang(lang);
  initReveal();
  syncLatestRelease();
})();

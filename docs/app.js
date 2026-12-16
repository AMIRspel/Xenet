(() => {
  const REPO = 'AMIRspel/Xenet';
  const FALLBACK_TAG = 'v1.3';
  const FALLBACK_VER = '1.3';

  const I18N = {
    fa: {
      title: 'Xenet — کلاینت سریع و مینیمال VPN برای اندروید، ویندوز و لینوکس',
      nav_download: 'دانلود',
      nav_features: 'امکانات',
      nav_guide: 'راهنمای نصب',
      hero_title: 'اتصال سریع، ساده و پایدار روی همه دستگاه‌ها',
      hero_sub: 'کلاینت سبک، متن‌باز و بدون تبلیغ با هسته جهانی Xray-Core و Turbo SSH. بدون تنظیمات پیچیده، فقط لینک کانفیگ یا سابسکریپشن را اضافه کنید و وصل شوید.',
      hero_all_platforms: 'سایر سیستم‌عامل‌ها',
      trust_free: 'کاملاً رایگان و متن‌باز',
      trust_noads: 'بدون تبلیغ و ردیابی',
      trust_direct: 'دانلود مستقیم از گیت‌هاب',
      dl_heading: 'دانلود مستقیم Xenet',
      dl_sub: 'سیستم‌عامل خود را انتخاب کنید — تمام فایل‌ها به‌صورت خودکار و مستقیم از آخرین ریلیز گیت‌هاب دریافت می‌شوند.',
      os_android: 'اندروید (Android)',
      req_android: 'اندروید ۷.۰ به بالا · همه گوشی‌ها',
      desc_android: 'نسخه Universal روی تمام گوشی‌ها بدون خطا نصب می‌شود و روی نسخه قبلی به‌راحتی آپدیت می‌شود.',
      btn_android_uni: 'دانلود APK (پیشنهادی همه گوشی‌ها)',
      os_windows: 'ویندوز (Windows)',
      req_windows: 'ویندوز ۱۰ و ۱۱ · ۶۴ بیتی',
      desc_windows: 'شامل هسته Xray-Core، درایور Wintun برای TUN Mode، حالت System Proxy و آیکون کنار ساعت.',
      btn_windows: 'دانلود نسخه ویندوز (.zip)',
      tip_windows: 'فایل ZIP را استخراج و Xenet.exe را اجرا کنید',
      os_linux: 'لینوکس (Linux)',
      req_linux: 'اوبونتو، دبیان، آرچ و فدورا · ۶۴ بیتی',
      desc_linux: 'نصب سریع با پکیج .deb یا اجرای مستقیم نسخه پرتابل، همراه با فعال‌سازی تک‌کلیکی TUN و System Tray.',
      btn_linux_deb: 'دانلود پکیج دبیان / اوبونتو (.deb)',
      btn_linux_tar: 'نسخه پرتابل (.tar.gz)',
      your_device: 'دستگاه شما',
      link_release: 'مشاهده صفحه ریلیز و تغییرات در گیت‌هاب',
      feat_heading: 'چرا Xenet؟',
      feat_sub: 'طراحی‌شده برای بیشترین سازگاری، سرعت واقعی و کاربری بی‌دردسر در شرایط سخت اینترنت.',
      f1_t: 'هسته جهانی Xray-Core',
      f1_d: 'پشتیبانی هم‌زمان از جدیدترین کانفیگ‌ها (VLESS Encryption، XHTTP، Reality) و کانفیگ‌های قدیمی (HTTPUpgrade، WS بدون TLS).',
      f2_t: 'پروتوکل پرسرعت Turbo SSH',
      f2_d: 'تونل SSH دوکاناله با سرعت بالا، پشتیبانی از SSH-SSL، قابلیت ویرایش سرورها و ایمپورت مستقیم لینک‌های npvt-ssh://.',
      f3_t: 'افزودن هوشمند + اسکن QR از گالری',
      f3_d: 'تشخیص خودکار هر کانفیگ یا لینک ساب با یک کلیک از کلیپ‌بورد (بدون پرسیدن اسم) + اسکنر مدرن QR با دوربین و انتخاب از گالری.',
      f4_t: 'مدیریت و آپدیت خودکار سابسکریپشن',
      f4_d: 'به‌روزرسانی خودکار لینک‌های اشتراک هر ۸ ساعت (قابل تنظیم)، نمایش نوار حجم مصرفی و روزهای باقی‌مانده هر اشتراک.',
      f5_t: 'تست سرعت واقعی و اتصال هوشمند',
      f5_d: 'تست پینگ و سرعت واقعی سرورها، انتخاب خودکار سریع‌ترین کانفیگ با یک کلیک و تست سرعت دقیق اینترنت روی کلادفلر.',
      f6_t: 'App Routing، کاشی سریع و System Tray',
      f6_d: 'تفکیک برنامه‌های ایرانی، کاشی نوتیفیکیشن اندروید، آیکون کنار ساعت ویندوز و لینوکس و بررسی خودکار آپدیت از داخل برنامه.',
      guide_heading: 'شروع در ۳ قدم ساده',
      guide_sub: 'در کمتر از یک دقیقه نصب کنید و وصل شوید.',
      s1_t: 'دانلود و نصب',
      s1_d: 'فایل مناسب دستگاهتان را از بالا دانلود و نصب کنید. در اندروید فایل APK را باز کنید و در ویندوز فایل ZIP را اکسترکت کنید.',
      s2_t: 'افزودن کانفیگ یا لینک ساب',
      s2_d: 'لینک کانفیگ یا سابسکریپشن خود را کپی کنید، وارد برنامه شوید، روی Add Config و سپس Paste from clipboard بزنید.',
      s3_t: 'اتصال با یک کلیک',
      s3_d: 'روی دکمه بزرگ Connect بزنید (یا با آیکون ⚡ سریع‌ترین سرور را خودکار پیدا کنید) و از اینترنت آزاد لذت ببرید.',
      footer_copy: 'کلاینت رایگان و متن‌باز VPN برای اندروید، ویندوز و لینوکس',
      ft_channel: 'کانال تلگرام',
      ft_bot: 'ربات تلگرام',
      ft_support: 'پشتیبانی',
      badge: (v) => `آخرین نسخه: ${v} · منتشر شد`,
      smart: {
        android: {
          btn: 'دانلود مستقیم برای اندروید',
          hint: 'مناسب همه گوشی‌های اندروید ۷ به بالا · فایل رسمی از GitHub Releases',
        },
        windows: {
          btn: 'دانلود مستقیم برای ویندوز (۶۴ بیتی)',
          hint: 'مناسب ویندوز ۱۰ و ۱۱ · شامل Xray-Core و TUN Mode',
        },
        linux: {
          btn: 'دانلود مستقیم برای لینوکس (.deb)',
          hint: 'مناسب اوبونتو و دبیان · نسخه پرتابل .tar.gz نیز در پایین موجود است',
        },
        other: {
          btn: 'دانلود آخرین نسخه Xenet',
          hint: 'نسخه‌های اندروید، ویندوز و لینوکس از گیت‌هاب قابل دانلود هستند',
        },
      },
    },
    en: {
      title: 'Xenet — Fast, Minimalist VPN Client for Android, Windows & Linux',
      nav_download: 'Download',
      nav_features: 'Features',
      nav_guide: 'Quick Guide',
      hero_title: 'Fast, simple & reliable VPN on every device',
      hero_sub: 'Lightweight, open-source, ad-free VPN client powered by Universal Xray-Core and Turbo SSH. No complex setup — paste your config or subscription and connect.',
      hero_all_platforms: 'All platforms',
      trust_free: '100% Free & Open Source',
      trust_noads: 'No ads or trackers',
      trust_direct: 'Direct from GitHub Releases',
      dl_heading: 'Direct Download',
      dl_sub: 'Choose your platform — every link connects automatically to the latest official GitHub Release.',
      os_android: 'Android',
      req_android: 'Android 7.0+ · All phones',
      desc_android: 'Universal APK works on every Android device and updates seamlessly over previous versions.',
      btn_android_uni: 'Download APK (Universal)',
      os_windows: 'Windows',
      req_windows: 'Windows 10 / 11 · 64-bit',
      desc_windows: 'Includes bundled Xray-Core, Wintun driver for TUN Mode, System Proxy, and native System Tray.',
      btn_windows: 'Download for Windows (.zip)',
      tip_windows: 'Extract the ZIP and run Xenet.exe',
      os_linux: 'Linux',
      req_linux: 'Ubuntu, Debian, Arch, Fedora · 64-bit',
      desc_linux: 'Easy .deb package or portable .tar.gz archive with one-click Polkit TUN setup and System Tray.',
      btn_linux_deb: 'Download Debian / Ubuntu (.deb)',
      btn_linux_tar: 'Portable archive (.tar.gz)',
      your_device: 'Your device',
      link_release: 'View release notes & changelog on GitHub',
      feat_heading: 'Why Xenet?',
      feat_sub: 'Engineered for maximum compatibility, real throughput, and effortless daily use.',
      f1_t: 'Universal Xray-Core',
      f1_d: 'Supports both cutting-edge configs (VLESS Encryption, XHTTP, Reality) and legacy configs (non-TLS HTTPUpgrade & WS).',
      f2_t: 'Turbo Dual-Session SSH',
      f2_d: 'High-speed SSH tunnel with SSH-SSL SNI support, built-in server editing, and direct npvt-ssh:// import.',
      f3_t: 'Smart 1-Tap Paste & QR Gallery',
      f3_d: 'Auto-detects any config or subscription from clipboard with automatic naming, plus modern camera & gallery QR scanning.',
      f4_t: 'Auto-Updating Subscriptions',
      f4_d: 'Automatically refreshes subscriptions every 8 hours (configurable) with visual data quota and expiry bars.',
      f5_t: 'Real Speed Test & Smart Connect',
      f5_d: 'Measures real proxy latency and download throughput, auto-picks the fastest server, and includes a Cloudflare speed test.',
      f6_t: 'App Routing, Quick Tile & Tray',
      f6_d: 'Per-app VPN bypass on Android, Quick Settings Tile, Windows/Linux System Tray, and in-app GitHub update checker.',
      guide_heading: 'Get started in 3 steps',
      guide_sub: 'Install and connect in under a minute.',
      s1_t: 'Download & Install',
      s1_d: 'Download the build for your device above. Open the APK on Android or extract the ZIP on Windows.',
      s2_t: 'Add Config or Subscription',
      s2_d: 'Copy your config or subscription link, open Xenet, tap Add Config, and tap Paste from clipboard.',
      s3_t: 'Connect in 1 Tap',
      s3_d: 'Tap the big Connect dial (or ⚡ to auto-pick the fastest server) and enjoy fast, reliable access.',
      footer_copy: 'Free, open-source VPN client for Android, Windows & Linux',
      ft_channel: 'Telegram Channel',
      ft_bot: 'Telegram Bot',
      ft_support: 'Support',
      badge: (v) => `Latest Release: ${v} · Available Now`,
      smart: {
        android: {
          btn: 'Download for Android',
          hint: 'Universal APK for Android 7.0+ · Official GitHub Release',
        },
        windows: {
          btn: 'Download for Windows (x64)',
          hint: 'Windows 10 & 11 · Bundled Xray-Core & TUN Mode',
        },
        linux: {
          btn: 'Download for Linux (.deb)',
          hint: 'Ubuntu / Debian · Portable .tar.gz also available below',
        },
        other: {
          btn: 'Download Latest Xenet',
          hint: 'Available for Android, Windows & Linux via GitHub Releases',
        },
      },
    },
  };

  let lang = localStorage.getItem('xenet-lang') || 'fa';
  let theme = localStorage.getItem('xenet-theme') || 'dark';
  let releaseTag = FALLBACK_TAG;
  let links = buildFallbackLinks(FALLBACK_TAG, FALLBACK_VER);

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
    $('size-linux-tar').textContent = links.linuxTar.size ? `(${links.linuxTar.size})` : '';

    $('link-sha-android').href = links.shaAndroid;
    $('link-sha-desktop').href = links.shaDesktop;

    // Highlight detected device card & smart hero CTA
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
      const ver = releaseTag.replace(/^v/i, '');
      links = buildFallbackLinks(releaseTag, ver);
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
    } catch (_) {
      // Fallback v1.3 links already active
    }
  }

  $('btn-lang').addEventListener('click', () => applyLang(lang === 'fa' ? 'en' : 'fa'));
  $('btn-theme').addEventListener('click', () => applyTheme(theme === 'dark' ? 'light' : 'dark'));

  applyTheme(theme);
  applyLang(lang);
  syncLatestRelease();
})();

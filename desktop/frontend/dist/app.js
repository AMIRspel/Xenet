(() => {
  const api = () => window.go && window.go.main && window.go.main.App;
  const $ = (id) => document.getElementById(id);

  let snap = null;
  let collapsed = new Set();
  let testScope = '';
  let lastSpeedReport = null;
  let toastTimer = null;
  let tunPrompted = false;
  let confirmAction = null;

  const ICONS = {
    more: '<svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><circle cx="12" cy="5" r="1.7"/><circle cx="12" cy="12" r="1.7"/><circle cx="12" cy="19" r="1.7"/></svg>',
    chev: '<svg class="group-chev" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><polyline points="9 18 15 12 9 6"/></svg>',
    bolt: '<svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round"><polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2"/></svg>',
    refresh: '<svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round"><polyline points="23 4 23 10 17 10"/><path d="M20.49 15a9 9 0 1 1-2.12-9.36L23 10"/></svg>',
    speed: '<svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round"><path d="M12 14l4-4"/><path d="M3.34 19a10 10 0 1 1 17.32 0"/></svg>',
    trash: '<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="3 6 5 6 21 6"/><path d="M19 6l-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6"/><path d="M10 11v6"/><path d="M14 11v6"/></svg>',
    edit: '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7"/><path d="M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z"/></svg>',
    copy: '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="9" y="9" width="13" height="13" rx="2"/><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/></svg>',
  };

  const reduceMotion = matchMedia('(prefers-reduced-motion: reduce)');
  const logo = $('power-btn').querySelector('.power-logo');
  let spinStart = null, frame, finish, previousState;
  function showConnection(state) {
    const now = performance.now();
    const starting = ['starting', 'testing', 'reconnecting', 'waiting_network'].includes(state);
    const success = state === 'connected';
    const fresh = success && previousState && !['connected', 'testing', 'starting', 'reconnecting'].includes(previousState);
    previousState = state;
    if (finish && success && !reduceMotion.matches) return 'starting';
    if (reduceMotion.matches || (!starting && !success)) {
      cancelAnimationFrame(frame);
      finish?.cancel();
      finish = spinStart = null;
      logo.style.transform = '';
      return state;
    }
    // The engine can finish between two frames. Complete the visible turn independently.
    const period = 2400;
    function rotate(time) {
      logo.style.transform = `rotate(${(time-spinStart)*360/period}deg)`;
      frame = requestAnimationFrame(rotate);
    }
    if ((starting || fresh) && spinStart === null) {
      spinStart = now;
      frame = requestAnimationFrame(rotate);
    }
    if (starting && finish) {
      finish.cancel();
      finish = null;
    }
    if (!success || spinStart === null) return state;

    cancelAnimationFrame(frame);
    const angle = (now-spinStart)*360/period % 360;
    const duration = Math.max(280, (360-angle)*4.3);
    logo.style.transform = '';
    spinStart = null;
    finish = logo.animate([{transform: `rotate(${angle}deg)`}, {transform: 'rotate(360deg)'}],
      {duration, easing: 'cubic-bezier(.32,.20,.27,1)'});
    finish.onfinish = () => {
      finish = null;
      render();
    };
    return 'starting';
  }

  const stage = $('power-btn').parentElement;
  if ('IntersectionObserver' in window) {
    const observer = new IntersectionObserver(([entry]) => {
      stage.classList.toggle('offscreen', !entry.isIntersecting);
    }, { root: $('main-scroll') });
    observer.observe(stage);
  }

  // Fallback for <dialog closedby="any"> on WebKitGTK
  if (!('closedBy' in HTMLDialogElement.prototype)) {
    const outside = (e, d) => {
      const r = d.getBoundingClientRect();
      return e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom;
    };
    document.querySelectorAll('dialog[closedby="any"]').forEach((d) => {
      let downOutside = false;
      d.addEventListener('pointerdown', (e) => { downOutside = outside(e, d); });
      d.addEventListener('pointerup', (e) => { if (downOutside && outside(e, d)) d.close(); });
    });
  }

  document.querySelectorAll('[data-close]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const d = $(btn.dataset.close);
      if (d && d.open) d.close();
    });
  });

  function actionButton(name, actions) {
    const trigger = document.createElement('button');
    trigger.type = 'button';
    trigger.className = 'card-action';
    trigger.setAttribute('aria-label', 'Actions for ' + name);
    trigger.setAttribute('aria-haspopup', 'dialog');
    trigger.innerHTML = ICONS.more;
    trigger.addEventListener('click', event => {
      event.stopPropagation();
      const dlg = $('dlg-actions');
      $('actions-title').textContent = name;
      $('action-list').replaceChildren(...actions);
      dlg.showModal();
    });
    return trigger;
  }

  function actionItem(button) {
    button.className = 'menu-item';
    button.append(document.createTextNode(button.title));
    button.addEventListener('click', () => $('dlg-actions').close(), { capture: true });
    return button;
  }

  function openConfirm(title, copy, label, onYes) {
    $('dlg-confirm-title').textContent = title;
    $('dlg-confirm-copy').textContent = copy;
    $('btn-confirm-yes').textContent = label || 'Delete';
    confirmAction = onYes;
    $('dlg-confirm').showModal();
  }

  $('btn-confirm-yes').addEventListener('click', () => {
    $('dlg-confirm').close();
    const fn = confirmAction;
    confirmAction = null;
    if (fn) fn();
  });

  function showToast(msg) {
    if (!msg) return;
    const t = $('toast');
    t.textContent = msg;
    t.hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { t.hidden = true; }, 3500);
  }

  function applyTheme(theme) {
    const meta = document.querySelector('meta[name="color-scheme"]');
    if (theme === 'light' || theme === 'dark') {
      meta.content = theme;
      try { localStorage.setItem('xenet-color-scheme', theme); } catch (_) {}
    } else {
      meta.content = 'light dark';
      try { localStorage.removeItem('xenet-color-scheme'); } catch (_) {}
    }
    document.querySelectorAll('#theme-seg .seg-btn').forEach((b) => {
      b.classList.toggle('active', b.dataset.theme === (theme || 'system'));
    });
  }

  function formatDuration(ms) {
    const s = Math.max(0, Math.floor(ms / 1000));
    const h = Math.floor(s / 3600);
    const m = Math.floor((s % 3600) / 60);
    const sec = s % 60;
    const pad = (n) => String(n).padStart(2, '0');
    return h > 0 ? `${pad(h)}:${pad(m)}:${pad(sec)}` : `${pad(m)}:${pad(sec)}`;
  }

  setInterval(() => {
    if (snap && snap.state === 'connected' && snap.connectedAt > 0) {
      $('active-timer').textContent = formatDuration(Date.now() - snap.connectedAt);
    }
  }, 1000);

  function qualityLabel(res) {
    if (!res) return null;
    if (res.error === 'HTTP_403') return { text: 'Test blocked (403)', cls: 'bad' };
    if (res.error) return { text: res.error, cls: 'bad' };
    if (res.mbps > 0) {
      const tag = res.mbps >= 15 ? 'Fast' : res.mbps >= 5 ? 'Good' : res.mbps >= 1.5 ? 'Fair' : 'Slow';
      const extra = res.loaded > 0 ? ` · ${res.loaded} ms under load` : ' · '+tag;
      return { text: `${res.ping} ms · ${res.mbps.toFixed(1)} Mbps${extra}`, cls: 'good' };
    }
    if (res.ping > 0) {
      if (res.kind === 'real') return { text: `${res.ping} ms · Speed unavailable`, cls: 'good' };
      const tag = res.ping <= 180 ? 'Fast' : res.ping <= 380 ? 'Good' : 'Slow';
      return { text: `${res.ping} ms · ${tag}`, cls: 'good' };
    }
    return null;
  }

  function scoreResult(r) {
    if (!r) return -1;
    if (r.error) return -2;
    if (r.mbps > 0) return 10000 + r.mbps / (1 + Math.max(1, r.ping || 250) / 250);
    if (r.ping > 0) return 1000 / r.ping;
    return -1;
  }

  function sortProfiles(list, results) {
    return [...list].sort((a, b) => scoreResult(results[b.id]) - scoreResult(results[a.id]));
  }

  let pageId = null;
  let pageIndex = 0;
  let pageCount = 0;

  function movePage(delta) {
    const target = pageIndex + delta;
    if (target < 0 || target >= pageCount) return;
    const heading = $('servers-heading');
    const offscreen = heading.getBoundingClientRect().top < $('main-scroll').getBoundingClientRect().top;
    pageIndex = target;
    pageId = null;
    render();
    if (offscreen) heading.scrollIntoView({ block: 'start', behavior: reduceMotion.matches ? 'instant' : 'smooth' });
    if (!reduceMotion.matches) {
      serverArea.querySelector('.group-card')?.animate([
        { opacity: .25, transform: `perspective(700px) translateX(${delta*35}px) rotateY(${delta*10}deg)` },
        { opacity: 1, transform: 'none' }
      ], {duration: 380, easing: 'ease-out'});
    }
  }

  $('prev-page').innerHTML = $('next-page').innerHTML = ICONS.chev;
  $('prev-page').onclick = () => movePage(-1);
  $('next-page').onclick = () => movePage(1);

  const entrance = window.IntersectionObserver && new IntersectionObserver(entries => {
    for (const {target, isIntersecting} of entries) {
      if (!isIntersecting) continue;
      entrance.unobserve(target);
      if (!reduceMotion.matches) target.animate([{transform:'translateY(9px)',opacity:.55},{transform:'none',opacity:1}], {duration:240,easing:'ease-out'});
    }
  }, {root: $('main-scroll')});
  const serverArea = $('groups-container');
  let touchStart;
  serverArea.addEventListener('touchstart', e => {
    touchStart = e.touches.length === 1 ? e.touches[0] : null;
  }, { passive: true });
  serverArea.addEventListener('touchcancel', () => { touchStart = null; });
  serverArea.addEventListener('touchend', e => {
    if (!touchStart) return;
    const dx = e.changedTouches[0].clientX - touchStart.clientX;
    const dy = e.changedTouches[0].clientY - touchStart.clientY;
    touchStart = null;
    if (Math.abs(dx) > 56 && Math.abs(dy) < 24) movePage(dx < 0 ? 1 : -1);
  }, { passive: true });

  function updatePager(sections) {
    pageCount = sections.length;
    $('servers-heading').hidden = !pageCount;
    $('server-pager').hidden = $('page-dots').hidden = pageCount < 2;
    const found = sections.findIndex(section => section.id === pageId);
    pageIndex = found >= 0 ? found : Math.max(0, Math.min(pageIndex, pageCount - 1));
    pageId = sections[pageIndex]?.id ?? null;
    if (pageCount < 2) return;
    $('prev-page').disabled = pageIndex === 0;
    $('next-page').disabled = pageIndex === pageCount - 1;
    $('page-number').textContent = (pageIndex + 1) + ' / ' + pageCount;
    const count = Math.min(7, pageCount);
    const start = Math.max(0, Math.min(pageIndex - 3, pageCount - count));
    const dots = $('page-dots');
    dots.replaceChildren();
    for (let i = 0; i < count; i++) {
      const dot = document.createElement('span');
      if (start + i === pageIndex) dot.className = 'current';
      dots.appendChild(dot);
    }
  }

  function render() {
    if (!snap) return;
    const state = showConnection(snap.state);
    const { kind, activeName, done, total, error, tun, data, updatingGroupId, connectedAt } = snap;
    const opts = (data && data.options) || {};
    const profiles = (data && data.profiles) || [];
    const groups = (data && data.groups) || [];
    const results = (data && data.results) || {};
    applyTheme(opts.theme || 'system');

    const mode = snap.mode || opts.mode;
    $('mode-proxy').classList.toggle('active', mode !== 'tun');
    $('mode-tun').classList.toggle('active', mode === 'tun');
    $('mode-tun').classList.toggle('tun-ready', !!(tun && tun.ready));

    const pBtn = $('power-btn');
    const busy = state !== 'idle';
    const connected = state === 'connected';
    pBtn.classList.toggle('connected', connected);
    stage.classList.toggle('online', connected);
    const action = snap.state === 'connected' ? 'Stop' : state === 'stopping' ? 'Stopping' : busy ? 'Cancel' : profiles.length ? 'Connect' : 'Add server';
    pBtn.setAttribute('aria-label', action);
    pBtn.title = action;

    let title = profiles.length ? 'Ready to connect' : 'No servers yet';
    const selected = profiles.find(p => p.id === data.selected);
    let sub = selected ? selected.name : profiles.length ? 'Select a server, then click Connect.' : 'Add a server before connecting.';
    if (connected) {
      title = "You're connected";
      sub = snap.mode === 'tun' ? 'Full-device TUN VPN active · click to disconnect.' : `System Proxy active (:${snap.httpPort}) · click to disconnect.`;
    } else if (state === 'starting') {
      title = kind === 'smart' ? 'Checking server quality…' : 'Connecting…';
      sub = 'Click again to cancel.';
    } else if (state === 'testing') {
      title = kind === 'smart' ? 'Comparing servers…' : 'Testing your servers';
      sub = `${done} of ${total} checked · click to stop`;
    } else if (state === 'stopping') {
      title = 'Stopping…';
      sub = 'Please wait a moment.';
    } else if (error) {
      title = 'Something needs attention';
      sub = friendlyError(error);
    }
    $('status-title').textContent = title;
    $('status-sub').textContent = sub;

    const actWrap = $('active-wrap');
    if (connected && activeName) {
      $('active-label').textContent = activeName;
      $('active-timer').textContent = connectedAt > 0 ? formatDuration(Date.now() - connectedAt) : '00:00';
      actWrap.hidden = false;
    } else {
      actWrap.hidden = true;
    }

    $('btn-toggle-lan').classList.toggle('on', opts.bypassLan !== false);
    $('badge-lan').textContent = opts.bypassLan !== false ? 'ON' : 'OFF';
    $('btn-toggle-iran').classList.toggle('on', !!opts.bypassIran);
    $('badge-iran').textContent = opts.bypassIran ? 'ON' : 'OFF';
    $('btn-toggle-sniff').classList.toggle('on', opts.sniffing !== false);
    $('badge-sniff').textContent = opts.sniffing !== false ? 'ON' : 'OFF';
    $('btn-toggle-tfo').classList.toggle('on', !!opts.tcpFastOpen);
    $('badge-tfo').textContent = opts.tcpFastOpen ? 'ON' : 'OFF';
    $('btn-settings-tun').classList.toggle('on', !!(tun && tun.ready));
    $('badge-tun').textContent = tun && tun.ready ? 'READY' : 'GRANT';
    $('sub-tun-status').textContent = (tun && tun.detail) || '';
    $('opt-dns').value = opts.dns || '1.1.1.1';
    $('opt-mtu').value = opts.mtuMode === 'auto' || (!opts.mtuMode && opts.mtu === 1400) ? 'auto' : String(opts.mtu || 1400);
    $('opt-strategy').value = opts.domainStrategy || 'AsIs';
    $('opt-mux').value = opts.mux || 'config';
    $('opt-fragment').value = opts.fragment || 'config';
    $('opt-keepalive').value = opts.keepAlive || 'config';
    $('opt-autoupdate').value = String(opts.subAutoUpdateHours ?? 8);
    $('opt-pingurl').value = opts.pingUrl || 'gstatic';

    entrance?.disconnect();
    const container = $('groups-container');
    const focusedKey = container.contains(document.activeElement)
      ? document.activeElement.dataset.focusKey : null;
    container.innerHTML = '';

    const manual = profiles.filter((p) => !p.group);
    const sections = [];
    if (manual.length) sections.push({ id: 'manual', name: 'My configs', group: null, items: manual });
    for (const g of groups) {
      sections.push({ id: g.id, name: g.name, group: g });
    }

    if (pageId === null && selected && pageCount === 0) pageId = selected.group || 'manual';
    updatePager(sections);
    if (sections.length === 0) {
      const empty = document.createElement('button');
      empty.className = 'empty-card';
      empty.innerHTML = '<strong>Import a subscription or config</strong><span>Paste a link, open a QR image, or enter SSH details.</span>';
      empty.addEventListener('click', () => $('dlg-add').showModal());
      container.appendChild(empty);
      return;
    }

    {
      const sec = sections[pageIndex];
      if (sec.group) sec.items = profiles.filter(p => p.group === sec.id);
      const isCollapsed = collapsed.has(sec.id);
      const card = document.createElement('div');
      card.className = 'group-card' + (isCollapsed ? '' : ' open');

      const head = document.createElement('button');
      head.dataset.focusKey = 'group-' + sec.id;
      head.setAttribute('aria-expanded', String(!isCollapsed));
      head.className = 'group-head';
      const upd = updatingGroupId === sec.id ? 'Updating servers…' : `${sec.items.length} server${sec.items.length === 1 ? '' : 's'}`;
      head.title = sec.name + (isCollapsed ? ' · Show servers' : ' · Hide servers');
      head.innerHTML = `<div class="group-meta"><div class="group-title">${esc(sec.name)}</div><div class="group-sub">${upd}</div></div>`;
      const toggleCollapse = () => {
        if (collapsed.has(sec.id)) collapsed.delete(sec.id); else collapsed.add(sec.id);
        render();
      };
      head.addEventListener('click', toggleCollapse);
      const subscription = document.createElement('div');
      subscription.className = 'subscription';
      const top = document.createElement('div');
      top.className = 'subscription-top';
      top.appendChild(head);
      subscription.appendChild(top);
      card.appendChild(subscription);

      if (sec.group && (sec.group.upload || sec.group.download || sec.group.total || sec.group.expire)) {
        const qb = document.createElement('div');
        qb.className = 'quota-box';
        const used = (sec.group.upload || 0) + (sec.group.download || 0);
        const totalB = sec.group.total || 0;
        const exp = sec.group.expire || 0;
        const nowMs = Date.now();
        const ratio = totalB > 0 ? Math.min(1, Math.max(0, used / totalB)) : -1;
        if (exp > 0) {
          const diff = exp * 1000 - nowMs;
          const days = Math.floor(diff / 86400000);
          const hours = Math.max(1, Math.floor(diff / 3600000));
          const expiry = diff <= 0 ? 'Expired' : days ? days + 'd left' : hours + 'h left';
          head.querySelector('.group-sub').textContent += ' · ' + expiry;
        }
        if (totalB > 0 || used > 0) {
          const label = document.createElement('div');
          label.className = 'quota-text';
          label.textContent = totalB > 0 ? fmtBytes(used) + ' / ' + fmtBytes(totalB) : fmtBytes(used) + ' used';
          qb.appendChild(label);
          if (ratio >= 0) {
            const track = document.createElement('div');
            track.className = 'quota-track';
            const fill = document.createElement('div');
            fill.className = 'quota-fill';
            fill.style.width = ratio * 100 + '%';
            track.appendChild(fill);
            qb.appendChild(track);
          }
          subscription.appendChild(qb);
        }
      }

      const active = connected && sec.items.some(p => p.id === snap.activeId);
      routeGlobe(subscription, active && (connectedAt || snap.activeId), active && snap.sourceCountry, active && snap.exitCountry);
      const actions = document.createElement('div');
      actions.className = 'subscription-actions';
      subscription.appendChild(actions);
      actions.setAttribute('role', 'group');
      actions.setAttribute('aria-label', sec.name);
      function addAction(label, icon, title, handle) {
        const button = document.createElement('button');
        button.type = 'button';
        button.innerHTML = icon;
        button.append(label);
        button.title = title;
        button.setAttribute('aria-label', title);
        button.dataset.focusKey = sec.id + '-' + label;
        button.addEventListener('click', handle);
        actions.appendChild(button);
        return button;
      }
      const smart = addAction('Smart Connect', ICONS.bolt, 'Smart Connect', () => {
        smartScope = sec.id;
        $('dlg-smart').showModal();
      });
      smart.disabled = busy && snap.state !== 'connected';
      const speed = addAction('Speed Test', ICONS.speed, 'Speed Test', () => openTests(sec.id));
      speed.disabled = busy && snap.state !== 'connected';
      if (sec.group) {
        const refresh = addAction('Update', ICONS.refresh, 'Update subscription', async () => {
          try {
            const n = await api().RefreshSubscription(sec.id);
            showToast(`Updated ${n} servers.`);
          } catch (e) { showToast(friendlyError(String(e))); }
        });
        refresh.disabled = !!updatingGroupId;
        refresh.setAttribute('aria-busy', String(updatingGroupId === sec.id));
      }
      addAction('Delete', ICONS.trash, 'Delete group', () => {
        openConfirm('Delete group?', `Remove "${sec.name}" and all ${sec.items.length} servers? This cannot be undone.`, 'Delete', () => {
          callSafe(() => api().DeleteGroup(sec.id));
        });
      });

      if (!isCollapsed && sec.items.length) {
        const listEl = document.createElement('div');
        listEl.className = 'server-list';
        for (const p of sortProfiles(sec.items, results)) {
          const row = document.createElement('div');
          const sel = data.selected === p.id;
          row.className = 'server-row' + (sel ? ' selected' : '');
          const q = qualityLabel(results[p.id]);
          const measurement = results[p.id];
          const details = [];
          if (measurement?.ping > 0 && !measurement.error) {
            details.push(`<span>${Number(measurement.ping)} ms <svg viewBox="0 0 18 16"><path d="M1 8h4l3-6 3 12 3-6h3"/></svg></span>`);
          }
          if (measurement?.mbps > 0) {
            details.push(`<span>${Number(measurement.mbps).toFixed(1)} Mbps <svg viewBox="0 0 18 16"><path d="M9 1v10m-4-4 4 4 4-4M3 14h12"/></svg></span>`);
          }
          const qHtml = details.length
            ? `<span class="measurements" title="${q ? esc(q.text) : ''}">${details.join('')}</span>`
            : `<button type="button" class="profile-test" ${busy && snap.state !== "connected" ? 'disabled' : ''}>${ICONS.speed}${measurement?.error ? 'Retry' : 'Test'}</button>`;
          row.innerHTML = `
            <button type="button" class="server-info" aria-pressed="${sel}">
              <div class="server-name">${esc(p.name?.trim() || p.host || p.protocol.toUpperCase())}</div>
              <div class="server-meta">${esc(p.protocol.toUpperCase())}</div>
            </button>
            ${qHtml}
          `;
          const test = row.querySelector('.profile-test');
          if (test) {
            test.title = q?.text || 'Test this server';
            test.setAttribute('aria-label', test.textContent + ' ' + p.name);
            test.dataset.focusKey = 'test-' + p.id;
            test.addEventListener('click', event => {
              event.stopPropagation();
              openTests('profile:' + p.id);
            });
          }
          row.querySelector('.server-info').title = [p.host, p.port].filter(Boolean).join(':');
          row.querySelector('.server-info').dataset.focusKey = 'profile-' + p.id;
          row.addEventListener('click', () => callSafe(() => api().SelectProfile(p.id)));

          const acts = [];
          if (p.protocol === 'ssh') {
            const ed = document.createElement('button');
            ed.type = 'button';
            ed.title = 'Edit SSH server';
            ed.innerHTML = ICONS.edit;
            ed.addEventListener('click', (e) => { e.stopPropagation(); openEditSSH(p); });
            acts.push(actionItem(ed));
          } else {
            const cp = document.createElement('button');
            cp.type = 'button';
            cp.title = 'Copy config JSON';
            cp.innerHTML = ICONS.copy;
            cp.addEventListener('click', async (e) => {
              e.stopPropagation();
              try {
                const raw = await api().CopyProfileJSON(p.id);
                await navigator.clipboard.writeText(raw);
                showToast('Config JSON copied.');
              } catch (_) { showToast('Could not copy config.'); }
            });
            acts.push(actionItem(cp));
          }
          const rm = document.createElement('button');
          rm.type = 'button';
          rm.title = 'Delete server';
          rm.innerHTML = ICONS.trash;
          rm.addEventListener('click', (e) => {
            e.stopPropagation();
            openConfirm('Delete server?', `Remove "${p.name}"?`, 'Delete', () => {
              callSafe(() => api().DeleteProfile(p.id));
            });
          });
          acts.push(actionItem(rm));
          row.appendChild(actionButton(p.name, acts));
          listEl.appendChild(row);
          if (entrance && !reduceMotion.matches) entrance.observe(row);
        }
        card.appendChild(listEl);
      }
      container.appendChild(card);
    }
    if (focusedKey) {
      const match = Array.from(container.querySelectorAll('[data-focus-key]'))
        .find(el => el.dataset.focusKey === focusedKey);
      if (match) match.focus({ preventScroll: true });
    }
  }

  function fmtBytes(b) {
    if (b < 1024) return `${b} B`;
    const kb = b / 1024;
    if (kb < 1024) return `${Math.round(kb)} KB`;
    const mb = kb / 1024;
    if (mb < 1024) return `${mb.toFixed(1)} MB`;
    const gb = mb / 1024;
    if (gb < 1024) return `${gb.toFixed(1)} GB`;
    return `${(gb / 1024).toFixed(2)} TB`;
  }

  function esc(s) {
    return String(s || '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  }

  function friendlyError(code) {
    const map = {
      TUN_PERMISSION_REQUIRED: 'TUN Mode requires system permission. Grant permission or switch to Proxy mode.',
      XRAY_NOT_FOUND: 'Bundled Xray engine binary was not found next to Xenet.',
      NO_PROFILE: 'Add and select a server first.',
      NETWORK_CHANGED: 'Your network changed. Run Smart Connect again.',
      NO_WORKING_SERVER: 'No working server found in this group.',
      SSH_HOST_KEY_CHANGED: 'SSH server key changed. Connection blocked. Verify the new key with your provider.',
      SSH_HOST_KEY_STORE: 'Could not save or read the trusted SSH server key.',
      SSH_AUTH_FAILED: 'SSH authentication failed. Check username and password.',
      SSH_CONNECT: 'Could not reach SSH server. Check host, port, and internet.',
      STORE_UNREADABLE: 'Cannot read store.json. Your saved file was left unchanged. Check permissions or restore a backup.',
      IMAGE_TOO_LARGE: 'Crop the image to the QR code and retry. Maximum 16 MiB and 16 megapixels.',
      GROUP_NOT_FOUND: 'This subscription has been removed.',
      UPDATE_IN_PROGRESS: 'Another subscription is updating. Try again when it finishes.',
      PROXY_SETUP_FAILED: 'Could not set the system proxy. Check desktop proxy permissions or use TUN mode.',
      PROXY_RESTORE_FAILED: 'Could not restore your previous proxy. Check system network settings.',
      BAD_PORT: 'Enter a port between 1 and 65535.',
      BAD_SSH_AUTH: 'Check the SSH credentials and saved private key.',
      BAD_URL: 'Enter an HTTP or HTTPS link without a username or password.',
      SUBSCRIPTION_TOO_LARGE: 'Subscription exceeds 4 MiB. Ask your provider for a smaller list.',
      NETWORK: 'Connection failed. Check your network and try again.',
      SUBSCRIPTION_HTML: 'Link returned a web page instead of a raw subscription.',
      CORE_START: 'Xray core failed to start for this config.',
    };
    return map[code] || code;
  }

  async function callSafe(fn) {
    try { await fn(); } catch (e) { showToast(friendlyError(String(e))); }
  }

  async function requestTunFlow() {
    try {
      const res = await api().RequestTunPermission();
      if ($('dlg-tun').open) $('dlg-tun').close();
      showToast(res.message || (res.granted ? 'TUN Mode ready!' : 'Permission not granted.'));
      if (res.granted && !res.relaunching) {
        snap = await api().GetSnapshot();
        render();
      }
    } catch (e) {
      showToast(String(e));
    }
  }

  function openEditSSH(p) {
    let user = '', pass = '', sni = '', gateway = '';
    try {
      const outs = JSON.parse(p.outbounds);
      const set = outs[0].settings || {};
      user = set.user || '';
      pass = set.password || '';
      sni = set.sni || '';
      gateway = set.udpgwPort || '';
    } catch (_) {}
    $('ssh-error').textContent = '';
    $('dlg-ssh-title').textContent = p ? 'Edit SSH Server' : 'Add SSH Server';
    $('ssh-id').value = p ? p.id : '';
    $('ssh-name').value = p ? p.name : '';
    $('ssh-host').value = p ? p.host : '';
    $('ssh-port').value = p ? String(p.port || 22) : '22';
    $('ssh-user').value = user;
    $('ssh-pass').value = pass;
    $('ssh-sni').value = sni;
    $('ssh-udp').value = gateway;
    $('dlg-ssh').showModal();
  }

  $('power-btn').addEventListener('click', () => {
    if (!snap) return;
    if (snap.state !== 'idle') {
      callSafe(() => api().Disconnect());
    } else if (!(snap.data && snap.data.profiles && snap.data.profiles.length)) {
      $('dlg-add').showModal();
    } else {
      callSafe(async () => {
        try {
          await api().Connect();
        } catch (e) {
          if (String(e).includes('TUN_PERMISSION_REQUIRED')) {
            $('dlg-tun-detail').textContent = snap.tun.detail;
            $('dlg-tun').showModal();
          } else {
            showToast(friendlyError(String(e)));
          }
        }
      });
    }
  });

  $('mode-proxy').addEventListener('click', () => {
    if (!snap) return;
    callSafe(() => api().SaveOptions({ ...snap.data.options, mode: 'proxy' }));
  });

  $('mode-tun').addEventListener('click', () => {
    if (!snap) return;
    if (!snap.tun || !snap.tun.ready) {
      $('dlg-tun-detail').textContent = (snap.tun && snap.tun.detail) || 'TUN Mode needs system permission.';
      $('dlg-tun').showModal();
      return;
    }
    callSafe(() => api().SaveOptions({ ...snap.data.options, mode: 'tun' }));
  });

  $('btn-grant-tun').addEventListener('click', requestTunFlow);
  $('btn-settings-tun').addEventListener('click', () => {
    if (snap && snap.tun && snap.tun.ready) showToast('TUN Mode permission is already active.');
    else requestTunFlow();
  });

  $('btn-settings').addEventListener('click', () => $('dlg-settings').showModal());
  $('btn-add').addEventListener('click', () => $('dlg-add').showModal());

  async function handleSmartText(raw) {
    const txt = (raw || '').trim();
    if (!txt) { showToast('Clipboard is empty.'); return; }
    if ((txt.startsWith('http://') || txt.startsWith('https://')) && !txt.includes('\n')) {
      showToast('Adding subscription…');
      try {
        const n = await api().AddSubscription('', txt);
        showToast(`Subscription added (${n} server${n === 1 ? '' : 's'}).`);
      } catch (e) {
        showToast(friendlyError(String(e)));
      }
      return;
    }
    try {
      const n = await api().ImportConfigs(txt);
      showToast(`Imported ${n} server${n === 1 ? '' : 's'}.`);
    } catch (e) {
      showToast(friendlyError(String(e)));
    }
  }

  function openSubEditor(group) {
    if ($('btn-save-sub').disabled) { showToast('Subscription update in progress.'); return; }
    $('sub-status').textContent = '';
    $('sub-id').value = group ? group.id : '';
    $('dlg-sub-title').textContent = group ? 'Edit Subscription' : 'Add Subscription';
    $('btn-save-sub').textContent = group ? 'Save & update' : 'Add subscription';
    $('sub-name').value = group ? (group.name || '') : '';
    $('sub-url').value = group ? (group.url || '') : '';
    $('dlg-sub').showModal();
  }

  function subscriptionHost(raw) {
    try { return new URL(raw).hostname || 'Private link'; }
    catch (_) { return 'Private link'; }
  }

  function renderSubsManager() {
    const opts = (snap && snap.data && snap.data.options) || {};
    $('subs-auto-update').value = String(opts.subAutoUpdateHours != null ? opts.subAutoUpdateHours : 8);
    const list = $('subs-list');
    list.innerHTML = '';
    const groups = (snap && snap.data && snap.data.groups) || [];
    const profiles = (snap && snap.data && snap.data.profiles) || [];
    if (!groups.length) {
      const empty = document.createElement('div');
      empty.className = 'subs-empty';
      empty.textContent = 'No subscriptions yet. Click "+ Add Subscription" above or paste a link from clipboard.';
      list.appendChild(empty);
      return;
    }
    groups.forEach((g) => {
      const count = profiles.filter((p) => p.group === g.id).length;
      const item = document.createElement('div');
      item.className = 'sub-item';
      item.innerHTML = `
        <div class="sub-item-head">
          <div>
            <div class="sub-item-title">${esc(g.name || 'Subscription')}</div>
            <div class="sub-item-meta">${count} server${count === 1 ? '' : 's'}</div>
          </div>
          <div class="sub-item-actions">
            <button type="button" class="icon-btn sm sub-act-refresh" title="Update"><svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="23 4 23 10 17 10"/><path d="M20.49 15a9 9 0 1 1-2.12-9.36L23 10"/></svg></button>
            <button type="button" class="icon-btn sm sub-act-edit" title="Edit"><svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 20h9"/><path d="M16.5 3.5a2.12 2.12 0 0 1 3 3L7 19l-4 1 1-4L16.5 3.5z"/></svg></button>
            <button type="button" class="icon-btn sm sub-act-del" title="Delete"><svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="3 6 5 6 21 6"/><path d="M19 6l-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6"/><path d="M10 11v6"/><path d="M14 11v6"/></svg></button>
          </div>
        </div>
        <div class="sub-item-url">${esc(subscriptionHost(g.url))}</div>
      `;
      item.querySelector('.sub-act-refresh').addEventListener('click', () => {
        $('dlg-subs').close();
        showToast('Updating subscription…');
        callSafe(async () => {
          const n = await api().RefreshSubscription(g.id);
          showToast(`Subscription updated (${n} servers).`);
        });
      });
      item.querySelector('.sub-act-edit').addEventListener('click', () => {
        $('dlg-subs').close();
        openSubEditor(g);
      });
      item.querySelector('.sub-act-del').addEventListener('click', () => {
        $('dlg-subs').close();
        openConfirm(`Delete “${g.name || 'Subscription'}”?`, `Remove this subscription and all ${count} servers inside it?`, 'Delete', () => {
          callSafe(() => api().DeleteGroup(g.id));
        });
      });
      list.appendChild(item);
    });
  }

  $('btn-paste-clip').addEventListener('click', async () => {
    $('dlg-add').close();
    try {
      const txt = (await navigator.clipboard.readText()).trim();
      await handleSmartText(txt);
    } catch (_) {
      showToast('Could not read clipboard. Copy a config or subscription link first.');
    }
  });

  $('btn-open-subs').addEventListener('click', () => {
    $('dlg-add').close();
    renderSubsManager();
    $('dlg-subs').showModal();
  });

  $('btn-subs-add').addEventListener('click', () => {
    $('dlg-subs').close();
    openSubEditor(null);
  });

  $('subs-auto-update').addEventListener('change', () => {
    if (!snap) return;
    const hrs = parseInt($('subs-auto-update').value, 10) || 0;
    callSafe(() => api().SaveOptions({ ...snap.data.options, subAutoUpdateHours: hrs }));
    showToast(hrs > 0 ? `Auto-update set to every ${hrs} hour${hrs === 1 ? '' : 's'}.` : 'Auto-update turned off.');
  });

  $('btn-open-ssh').addEventListener('click', () => { $('dlg-add').close(); openEditSSH(null); });

  $('btn-open-qr').addEventListener('click', async () => {
    $('dlg-add').close();
    try {
      const decoded = await api().ScanQRImageFile();
      if (!decoded) return;
      await handleSmartText(decoded);
    } catch (e) {
      const msg = String(e);
      if (msg.includes('QR_NOT_FOUND')) showToast('No QR code found in this image.');
      else if (msg.includes('UNSUPPORTED_IMAGE')) showToast('Unsupported image format. Choose a PNG, JPG, or GIF.');
      else showToast(friendlyError(msg));
    }
  });

  $('btn-save-import').addEventListener('click', async () => {
    const raw = $('import-text').value.trim();
    if (!raw) return;
    try {
      const n = await api().ImportConfigs(raw);
      $('dlg-import').close();
      showToast(`Imported ${n} server${n === 1 ? '' : 's'}.`);
    } catch (e) { showToast(friendlyError(String(e))); }
  });

  $('btn-save-sub').addEventListener('click', async () => {
    const id = $('sub-id').value.trim();
    const name = $('sub-name').value.trim();
    const url = $('sub-url').value.trim();
    const save = $('btn-save-sub');
    const status = $('sub-status');
    const dialog = $('dlg-sub');
    if (save.disabled || !$('sub-url').reportValidity()) return;
    save.disabled = true;
    $('sub-name').readOnly = $('sub-url').readOnly = true;
    status.textContent = id ? 'Updating subscription…' : 'Adding subscription…';
    try {
      const n = id
        ? await api().EditSubscription(id, name, url)
        : await api().AddSubscription(name, url);
      dialog.close();
      showToast(`Subscription ${id ? 'updated' : 'added'} (${n} server${n === 1 ? '' : 's'}).`);
    } catch (e) {
      const message = friendlyError(String(e));
      if (dialog.open) status.textContent = message;
      else showToast(message);
    } finally {
      save.disabled = false;
      $('sub-name').readOnly = $('sub-url').readOnly = false;
      if (!dialog.open) $('sub-url').value = '';
    }
  });

  for (const [dialog, field] of [['dlg-ssh', 'ssh-pass'], ['dlg-sub', 'sub-url'], ['dlg-import', 'import-text']]) {
    $(dialog).addEventListener('close', () => {
      if (!$(dialog).open) $(field).value = '';
    });
  }

  $('btn-save-ssh').addEventListener('click', async () => {
    if (!$('ssh-port').reportValidity() || !$('ssh-udp').reportValidity()) return;
    const payload = {
      id: $('ssh-id').value,
      name: $('ssh-name').value.trim(),
      host: $('ssh-host').value.trim(),
      port: $('ssh-port').valueAsNumber || 22,
      udpgwPort: $('ssh-udp').valueAsNumber || 0,
      user: $('ssh-user').value.trim(),
      password: $('ssh-pass').value,
      sni: $('ssh-sni').value.trim(),
    };
    try {
      await api().AddOrEditSSH(payload);
      $('dlg-ssh').close();
      showToast(payload.id ? 'SSH server updated.' : 'SSH server added.');
    } catch (e) { $('ssh-error').textContent = friendlyError(String(e)); }
  });

  let smartScope = '';
  for (const mode of ['daily', 'speed']) {
    $(`smart-${mode}`).addEventListener('click', () => {
      $('dlg-smart').close();
      callSafe(() => api().SmartConnect(smartScope, mode));
    });
  }
  function openTests(scope) {
    testScope = scope;
    const single = scope.startsWith('profile:');
    $('dlg-test-title').textContent = single ? 'Test server' : 'Connection tests';
    $('btn-run-ping').textContent = single ? 'Real Ping' : 'Real Ping (5× parallel)';
    $('test-warning').hidden = snap.state !== 'connected';
    $('dlg-test').showModal();
  }
  $('btn-run-ping').addEventListener('click', () => { $('dlg-test').close(); callSafe(() => api().StartPing(testScope)); });
  $('btn-run-real').addEventListener('click', () => { $('dlg-test').close(); callSafe(() => api().StartRealTest(testScope)); });

  document.querySelectorAll('#theme-seg .seg-btn').forEach((btn) => {
    btn.addEventListener('click', () => {
      if (!snap) return;
      const opts = { ...snap.data.options, theme: btn.dataset.theme };
      applyTheme(opts.theme);
      callSafe(() => api().SaveOptions(opts));
    });
  });

  $('btn-toggle-lan').addEventListener('click', () => {
    if (!snap) return;
    callSafe(() => api().SaveOptions({ ...snap.data.options, bypassLan: !(snap.data.options.bypassLan !== false) }));
  });

  $('btn-toggle-iran').addEventListener('click', () => {
    if (!snap) return;
    callSafe(() => api().SaveOptions({ ...snap.data.options, bypassIran: !snap.data.options.bypassIran }));
  });

  $('btn-toggle-sniff').addEventListener('click', () => {
    if (!snap) return;
    callSafe(() => api().SaveOptions({ ...snap.data.options, sniffing: !(snap.data.options.sniffing !== false) }));
  });

  $('btn-toggle-tfo').addEventListener('click', () => {
    if (!snap) return;
    callSafe(() => api().SaveOptions({ ...snap.data.options, tcpFastOpen: !snap.data.options.tcpFastOpen }));
  });

  $('opt-dns').addEventListener('change', () => {
    if (!snap) return;
    callSafe(() => api().SaveOptions({ ...snap.data.options, dns: $('opt-dns').value }));
  });

  $('opt-mtu').addEventListener('change', () => {
    if (!snap) return;
    callSafe(() => api().SaveOptions({ ...snap.data.options, mtuMode: $('opt-mtu').value === 'auto' ? 'auto' : 'manual', mtu: parseInt($('opt-mtu').value, 10) || 1400 }));
  });

  $('opt-strategy').addEventListener('change', () => {
    if (!snap) return;
    callSafe(() => api().SaveOptions({ ...snap.data.options, domainStrategy: $('opt-strategy').value }));
  });

  $('opt-mux').addEventListener('change', () => {
    if (!snap) return;
    callSafe(() => api().SaveOptions({ ...snap.data.options, mux: $('opt-mux').value }));
  });

  $('opt-fragment').addEventListener('change', () => {
    if (!snap) return;
    callSafe(() => api().SaveOptions({ ...snap.data.options, fragment: $('opt-fragment').value }));
  });

  $('opt-keepalive').addEventListener('change', () => {
    if (!snap) return;
    callSafe(() => api().SaveOptions({ ...snap.data.options, keepAlive: $('opt-keepalive').value }));
  });

  $('opt-autoupdate').addEventListener('change', () => {
    if (!snap) return;
    callSafe(() => api().SaveOptions({ ...snap.data.options, subAutoUpdateHours: parseInt($('opt-autoupdate').value, 10) || 0 }));
  });

  $('opt-pingurl').addEventListener('change', () => {
    if (!snap) return;
    callSafe(() => api().SaveOptions({ ...snap.data.options, pingUrl: $('opt-pingurl').value }));
  });

  $('btn-open-speedtest').addEventListener('click', () => { $('dlg-settings').close(); $('dlg-speed').showModal(); });

  $('btn-start-speed').addEventListener('click', async () => {
    const btn = $('btn-start-speed');
    btn.disabled = true;
    btn.textContent = 'Testing Cloudflare…';
    $('speed-verdict').textContent = 'Measuring 5-sample ping, jitter, download & upload…';
    $('speed-cards').innerHTML = '';
    $('btn-copy-speed').hidden = true;
    $('gauge-fill').style.strokeDashoffset = '180';
    try {
      const rep = await api().RunSpeedTest();
      lastSpeedReport = rep;
      const primary = rep.vpn && rep.vpn.ok ? rep.vpn : rep.direct;
      const mbps = primary && primary.downloadMbps > 0 ? primary.downloadMbps : 0;
      $('speed-val').textContent = mbps.toFixed(1);
      $('gauge-fill').style.strokeDashoffset = String(Math.round(245 * (1 - Math.min(1, mbps / 100))));
      $('speed-verdict').textContent = rep.verdict;
      const cards = $('speed-cards');
      const addCard = (title, p) => {
        if (!p) return;
        const el = document.createElement('div');
        el.className = 'speed-card';
        if (!p.ok) {
          el.innerHTML = `<strong>${esc(title)}</strong><span>Failed (${esc(p.error || 'NETWORK')})</span>`;
        } else {
          el.innerHTML = `
            <strong>${esc(title)}</strong>
            <span>Ping: ${p.pingMs} ms · Jitter: ${p.jitterMs} ms</span>
            <span>Down: ${p.downloadMbps >= 0 ? p.downloadMbps.toFixed(1) + ' Mbps' : '—'} · Up: ${p.uploadMbps >= 0 ? p.uploadMbps.toFixed(1) + ' Mbps' : '—'}</span>
            <span>${esc(p.isp || 'Unknown ISP')} ${p.country ? '(' + esc(p.country) + ')' : ''} · ${esc(p.ip || '')}</span>
          `;
        }
        cards.appendChild(el);
      };
      if (rep.vpn) addCard(`VPN (${rep.serverName || 'Active'})`, rep.vpn);
      if (rep.direct) addCard('Direct Internet', rep.direct);
      $('btn-copy-speed').hidden = false;
    } catch (e) {
      $('speed-verdict').textContent = 'Speed test failed: ' + String(e);
    } finally {
      btn.disabled = false;
      btn.textContent = 'Run Again';
    }
  });

  $('btn-copy-speed').addEventListener('click', async () => {
    if (!lastSpeedReport) return;
    try {
      await navigator.clipboard.writeText(lastSpeedReport.verdict);
      showToast('Speed report copied.');
    } catch (_) {}
  });

  let release, ready = false, updating = false;
  const updateBtn = $('btn-open-update'), updateStatus = $('update-status');
  const progress = $('update-progress');
  window.runtime?.EventsOn?.('update-progress', n => {
    progress.value = n;
    updateStatus.textContent = n === 100 ? 'Verifying download…' : 'Downloading • ' + n + '%';
  });

  const hint = $('update-hint');
  let nextCheck = 0, pendingCheck, initialized = false;
  function checkRelease() {
    if (!pendingCheck) {
      pendingCheck = api().CheckForUpdates().then(res => {
        if (res.ok) {
          nextCheck = Date.now() + 15 * 60 * 1000;
          hint.hidden = !res.updateAvailable;
          $('btn-check-update').classList.toggle('on', res.updateAvailable);
          if (res.updateAvailable) {
            hint.title = 'Xenet ' + res.latestVersion + ' available. Show update instructions.';
            hint.setAttribute('aria-label', hint.title);
            $('badge-update').textContent = 'NEW';
            $('sub-update-status').textContent = res.latestVersion + ' available';
          } else {
            $('badge-update').textContent = 'LATEST';
            $('sub-update-status').textContent = 'Up to date (v' + res.currentVersion + ')';
          }
        }
        return res;
      }).finally(() => { pendingCheck = null; });
    }
    return pendingCheck;
  }

  function checkOnEntry() {
    if (!initialized || ready || updating || pendingCheck || Date.now() < nextCheck) return;
    nextCheck = Date.now() + 60000;
    checkRelease().catch(() => {}); // Stay quiet if the startup check fails.
  }
  window.addEventListener('focus', checkOnEntry);
  hint.addEventListener('click', () => {
    openConfirm('Update available',
      'Open Settings and choose Check for Updates. Review the changes, download the update, then confirm installation.',
      'Open Settings', () => {
        $('dlg-settings').showModal();
        const card = $('btn-check-update');
        card.focus();
        card.scrollIntoView({block: 'center'});
      });
  });

  $('btn-check-update').addEventListener('click', async () => {
    if (updating) { $('dlg-settings').close(); $('dlg-update').showModal(); return; }
    $('btn-check-update').disabled = true;
    $('badge-update').textContent = '…';
    $('sub-update-status').textContent = 'Checking GitHub Releases…';
    try {
      const res = await checkRelease();
      if (!res.ok) {
        $('badge-update').textContent = 'RETRY';
        $('sub-update-status').textContent = `Check failed (${res.error || 'NETWORK'})`;
        showToast('Could not check for updates.');
        return;
      }
      if (!res.updateAvailable) {
        $('badge-update').textContent = 'LATEST';
        $('sub-update-status').textContent = `Up to date (v${res.currentVersion})`;
        showToast(`Xenet v${res.currentVersion} is already up to date.`);
        return;
      }
      ready = ready && release?.latestVersion === res.latestVersion && release.asset.digest === res.asset.digest;
      release = res;
      progress.hidden = true;
      $('update-notes').textContent = (res.notes || 'No release notes provided.').replace(/^#{1,6} +/gm, '');
      updateBtn.textContent = ready ? 'Install update' : res.asset.name ? 'Download update' : 'View release';
      updateStatus.textContent = ready ? 'Verified • Installing will interrupt your VPN.' : res.asset.name ?
        (res.asset.size / 1e6).toFixed(1) + ' MB • ' + res.asset.name.split('-').slice(2).join('-') : 'Verified package not available yet.';
      $('badge-update').textContent = res.latestVersion;
      $('sub-update-status').textContent = `New version ${res.latestVersion} available!`;
      $('dlg-settings').close();
      $('dlg-update-copy').textContent = 'v' + res.currentVersion + '  →  ' + res.latestVersion;
      $('dlg-update').showModal();
    } catch (e) {
      $('badge-update').textContent = 'CHECK';
      showToast(String(e));
    } finally { $('btn-check-update').disabled = false; }
  });

  updateBtn.addEventListener('click', async () => {
    if (!release || updating) return;
    if (!release.asset.name) return callSafe(() => api().OpenExternal(release.releaseUrl));
    updating = updateBtn.disabled = true;
    try {
      if (!ready) {
        progress.hidden = false;
        progress.value = 0;
        updateStatus.textContent = 'Starting download…';
        await api().DownloadUpdate(release.latestVersion);
        ready = true;
        updateStatus.textContent = 'Verified • Installing will interrupt your VPN.';
        updateBtn.textContent = release.asset.name.endsWith('.deb') ? 'Open installer' : 'Install and restart';
      } else {
        updateStatus.textContent = 'Preparing installation…';
        await api().InstallUpdate(release.latestVersion);
        updateStatus.textContent = release.asset.name.endsWith('.deb') ? 'Confirm installation, then restart Xenet.' : 'Restarting Xenet…';
      }
    } catch (e) {
      updateStatus.textContent = String(e);
      updateBtn.textContent = ready ? 'Retry installation' : 'Retry download';
    } finally {
      updating = updateBtn.disabled = false;
      progress.hidden = true;
    }
  });

  document.querySelectorAll('.contact-link').forEach((btn) => {
    btn.addEventListener('click', () => callSafe(() => api().OpenExternal(btn.dataset.url)));
  });

  async function smartPasteNow() {
    try {
      const txt = (await navigator.clipboard.readText()).trim();
      await handleSmartText(txt);
    } catch (_) {
      showToast('Could not read clipboard. Copy a config or subscription link first.');
    }
  }

  // Layout-independent keyboard shortcuts (works in both English & Persian keyboard layouts!)
  window.addEventListener('keydown', (e) => {
    const tag = (document.activeElement && document.activeElement.tagName || '').toLowerCase();
    const typing = tag === 'input' || tag === 'textarea' || tag === 'select';
    const anyModal = !!document.querySelector('dialog[open]');
    if (e.repeat || e.isComposing || anyModal || e.defaultPrevented) return;
    if (!typing && e.ctrlKey && e.shiftKey && e.code === 'KeyX') {
      e.preventDefault();
      $('power-btn').click();
    } else if (tag === 'body' && e.code === 'Space') {
      e.preventDefault();
      $('power-btn').click();
    } else if (!typing && e.ctrlKey && !e.shiftKey && e.code === 'KeyV') {
      e.preventDefault();
      smartPasteNow();
    } else if (e.ctrlKey && !e.shiftKey && e.code === 'KeyN') {
      e.preventDefault();
      $('dlg-add').showModal();
    } else if (e.ctrlKey && e.code === 'Comma') {
      e.preventDefault();
      $('dlg-settings').showModal();
    } else if (e.ctrlKey && !e.shiftKey && e.code === 'KeyT') {
      e.preventDefault();
      $('dlg-speed').showModal();
    }
  });

  async function init() {
    if (!api()) { setTimeout(init, 100); return; }
    if (window.runtime && window.runtime.EventsOn) {
      window.runtime.EventsOn('state', (s) => { snap = s; render(); });
    }
    snap = await api().GetSnapshot();
    render();
    initialized = true;
    checkOnEntry();

    if (!tunPrompted && snap.tun && !snap.tun.ready && snap.tun.canRequest) {
      tunPrompted = true;
      $('dlg-tun-detail').textContent = snap.tun.detail;
      setTimeout(() => { if (!$('dlg-tun').open) $('dlg-tun').showModal(); }, 350);
    }
  }

  init();
})();

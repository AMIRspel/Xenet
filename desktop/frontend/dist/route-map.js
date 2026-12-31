// The night atlas is equirectangular. Place the route to the right of the
// labels; distant endpoints zoom out together, crossing the date line if needed.
const routeMap = (() => {
  const atlas = fetch('atlas/world.json').then(r => r.json()).then(data => data.countries).catch(() => null);
  const reduced = matchMedia('(prefers-reduced-motion: reduce)');
  let lastKey, started, observer;

  function layout(canvas, bodyHeight, a, b) {
    const w = canvas.clientWidth, h = canvas.clientHeight;
    const origin = a || b || [32,42];
    const dest = b || origin;
    const lon = ((dest[0] - origin[0] + 540) % 360) - 180;
    const lat = dest[1] - origin[1];
    const scale = Math.min(.38*w / Math.max(37,Math.abs(lon)),
                           .445*bodyHeight / Math.max(17,Math.abs(lat)));
    const midX = w*.695, midY = bodyHeight*.482;
    const left = midX - (180+origin[0]+lon/2)*scale;
    const top = midY - (90-origin[1]-lat/2)*scale;
    const pixels = Math.min(3, window.devicePixelRatio || 1);
    canvas.width = Math.round(pixels*w);
    canvas.height = Math.round(pixels*h);
    canvas.style.setProperty('--extent', (360*scale)+'px '+(180*scale)+'px');
    canvas.style.setProperty('--origin',left+'px '+top+'px');
    const ctx = canvas.getContext('2d');
    ctx.scale(pixels,pixels);
    const dx = lon*scale, dy = -lat*scale;
    const x = midX-dx/2, y = midY-dy/2, u = midX+dx/2, v = midY+dy/2;
    const mint = '#c1ffdd';
    ctx.lineCap = 'round';
    function pin(px,py,pulse) {
      ctx.shadowColor = '#87ffc4';
      ctx.shadowBlur = 6*pixels;
      ctx.fillStyle = mint;
      ctx.strokeStyle = mint;
      ctx.lineWidth = .8;
      for (const [radius,opacity] of [[4,1],[6.5,.9],[10,.55],[15,.32],[21,.2]]) {
        ctx.globalAlpha = opacity;
        ctx.beginPath();
        ctx.arc(px,py,radius*.84 + (radius>8 ? 5*pulse : 0),0,2*Math.PI);
        if (radius===4) ctx.fill(); else ctx.stroke();
      }
      ctx.globalAlpha = 1;
      ctx.shadowBlur = 0;
    }
    const route = new Path2D();
    route.moveTo(x,y);
    const bend = Math.abs(dx)<Math.abs(dy) ? .26*dy : 0;
    route.bezierCurveTo(x+.45*dx+bend,y,u-.45*dx-bend,v,u,v);
    function frame(now) {
      if (!canvas.isConnected) return;
      const elapsed = reduced.matches ? 2600 : Math.min(2600,now-started);
      const t = Math.min(1,Math.max(0,elapsed/1700));
      const travel = t*t*(3-2*t);
      ctx.clearRect(0,0,w,h);
      if (a && b && a !== b) {
        ctx.save();
        ctx.strokeStyle = mint;
        ctx.shadowColor = '#91f8be';
        const length = Math.hypot(dx,dy)*1.3;
        ctx.setLineDash([travel*length,2*length]);
        for (const [width,alpha,blur] of [[7,.09,10],[3,.31,5],[1.45,1,3]]) {
          ctx.globalAlpha = alpha;
          ctx.lineWidth = width;
          ctx.shadowBlur = blur*pixels;
          ctx.stroke(route);
        }
        ctx.restore();
        pin(x,y,0);
      }
      const arrival = a && b && a!==b ? 1700 : 0;
      if (elapsed>=arrival) pin(u,v,Math.sin(Math.PI*(elapsed-arrival)/900));
      if (elapsed<arrival+900) requestAnimationFrame(frame);
    }
    if (a || b) frame(performance.now());
  }

  return async (card, session, source, exit, animate) => {
    observer?.disconnect();
    const canvas = document.createElement('canvas');
    canvas.setAttribute('aria-hidden','true');
    const label = document.createElement('div');
    label.className = 'route-label';
    card.prepend(canvas);
    card.append(label);
    const countries = await atlas;
    if (!card.isConnected) return;
    const a = countries?.[source], b = countries?.[exit];
    if (session) {
      const key = [session,source,exit].join('/');
      if (lastKey !== key) {
        lastKey = key;
        started = animate ? performance.now() : -Infinity;
      }
      if (a && b) label.textContent = a[2] + '  →  ' + b[2];
      else if (b) label.textContent = 'VPN exit  ·  ' + b[2];
      else if (a) label.textContent = 'Origin  ·  ' + a[2];
      else label.textContent = '●  Connected';
      label.title = a && b ? 'Network origin → VPN exit' : 'The route needs both country codes';
    }
    const bar = card.querySelector('.subscription-actions');
    const resize = () => layout(canvas,bar.offsetTop,a,b);
    observer = new ResizeObserver(resize);
    observer.observe(card);
    observer.observe(bar);
  };
})();

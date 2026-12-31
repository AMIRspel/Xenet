// Orthographic globe, in a 180-unit square. The atlas stores tiled coastline
// polygons in tenths of a degree. Project their unit vectors once per frame.
const routeGlobe = (() => {
  const rad = Math.PI / 180;
  const reduced = matchMedia('(prefers-reduced-motion: reduce)');
  const duration = 3200;
  let lastRoute, started;
  function vector(lon, lat) {
    const k = Math.cos(lat * rad);
    return [k * Math.cos(lon * rad), k * Math.sin(lon * rad), Math.sin(lat * rad)];
  }
  const atlas = fetch('atlas/world.json').then(r => r.json()).then(data => {
    const land = data.land.map(ring => {
      const points = [];
      for (let i = 0; i < ring.length; i += 2) points.push(vector(ring[i]/10, ring[i+1]/10));
      return points;
    });
    return { land, countries: data.countries };
  }).catch(() => null);
  const grid = [];
  for (let lon = -180; lon < 180; lon += 30) {
    grid.push(Array.from({length: 61}, (_,i) => vector(lon, i*3-90)));
  }
  for (let lat = -60; lat <= 60; lat += 30) {
    grid.push(Array.from({length: 121}, (_,i) => vector(i*3, lat)));
  }
  function ease(t) {
    t = Math.min(1, Math.max(0, t));
    return t*t*(3-2*t);
  }

  // Follow the shorter longitude across the date line. Ease toward the
  // geographic midpoint as the light flies so both pins remain in view.
  function camera(a, b, time) {
    const source = a || b || [24,28];
    const start = vector(...source);
    const end = b ? vector(...b) : start;
    const [x,y,z] = start.map((v,i) => v+end[i]);
    const lon = Math.atan2(y,x);
    const lat = Math.atan2(z,Math.hypot(x,y));
    const turn = ease(time / 970);
    const follow = ease((time-650)/1630);
    const initial = source[0]*rad - (1-turn)*.83;
    const yaw = initial + Math.atan2(Math.sin(lon-initial), Math.cos(lon-initial))*follow;
    const pitch = (source[1]*rad - (1-turn)*.18)*(1-follow) + lat*follow;
    const cos = Math.cos(yaw), sin = Math.sin(yaw);
    const up = Math.sin(pitch), forward = Math.cos(pitch);
    return ([x,y,z], out) => {
      const horizontal = cos*x + sin*y;
      const depth = forward*horizontal + up*z;
      // Tiles cross the limb by at most 15 degrees. Flatten the hidden
      // part onto the rim to keep the continents from folding back.
      const scale = 76 / (depth < 0 ? Math.max(.01,Math.sqrt(1-depth*depth)) : 1);
      out[0] = 90 + scale*(cos*y - sin*x);
      out[1] = 90 - scale*(forward*z - up*horizontal);
      return depth;
    };
  }

  function draw(canvas, land, a, b, now) {
    if (!canvas.isConnected) return;
    const ctx = canvas.getContext('2d');
    const time = a && b && !reduced.matches ? Math.min(duration,now-started) : duration;
    const project = camera(a,b,time);
    const point = [0,0];
    ctx.setTransform(3,0,0,3,0,0);
    ctx.clearRect(0,0,180,180);

    function circle(x,y,r,color,stroke = 0) {
      ctx.beginPath();
      ctx.arc(x,y,r,0,2*Math.PI);
      if (stroke) {
        ctx.strokeStyle = color;
        ctx.lineWidth = stroke;
        ctx.stroke();
      } else {
        ctx.fillStyle = color;
        ctx.fill();
      }
    }
    const atmosphere = ctx.createRadialGradient(90,90,73,90,90,90);
    atmosphere.addColorStop(0,'#e1edff4d');
    atmosphere.addColorStop(.33,'#c7deff14');
    atmosphere.addColorStop(1,'#c7deff00');
    circle(90,90,90,atmosphere);
    const water = ctx.createRadialGradient(54,27,0,90,90,76);
    water.addColorStop(0,'#404650');
    water.addColorStop(.7,'#191d23');
    water.addColorStop(1,'#090c11');
    circle(90,90,76,water);
    ctx.save();
    ctx.clip();
    ctx.beginPath();
    for (const ring of land) {
      // Skip a tile when all of it lies behind the horizon.
      if (!ring.some(p => project(p,point) >= 0)) continue;
      for (let i=0; i<ring.length; i++) {
        project(ring[i],point);
        if (i===0) ctx.moveTo(...point);
        else ctx.lineTo(...point);
      }
      ctx.closePath();
    }
    const earth = ctx.createLinearGradient(64,22,121,152);
    earth.addColorStop(0,'#bec4cb');
    earth.addColorStop(.53,'#797f88');
    earth.addColorStop(1,'#3b4149');
    ctx.fillStyle = earth;
    ctx.fill();

    ctx.beginPath();
    for (const line of grid) {
      let visible = false;
      for (const p of line) {
        if (project(p,point)<0) { visible = false; continue; }
        if (visible) ctx.lineTo(...point);
        else ctx.moveTo(...point);
        visible = true;
      }
    }
    ctx.lineWidth = .55;
    ctx.strokeStyle = '#ffffff22';
    ctx.stroke();
    ctx.restore();
    const rim = ctx.createRadialGradient(90,90,62,90,90,76);
    rim.addColorStop(0,'#12182400');
    rim.addColorStop(.78,'#0b101742');
    rim.addColorStop(1,'#eaf6ff50');
    circle(90,90,76,rim);
    circle(90,90,76,'#ffffff75',.85);

    const origin = [], exit = [];
    if (a) project(vector(...a),origin);
    const visible = b && project(vector(...b),exit) >= -1e-6;
    const arrival = a !== b ? 2330 : 930;
    if (a && b && a !== b) {
      // Draw only the portion already traversed. For a distant destination
      // the leading point first follows the visible side of the horizon.
      const [x,y] = origin, [u,v] = exit;
      const dx = u-x, dy = v-y, length = Math.hypot(dx,dy);
      const bend = Math.max(17,Math.min(52,length*.7));
      // Keep the bend on the same side as the globe rotates past a meridian.
      const direction = Math.sin((b[0]-a[0])*rad)<0 ? 1 : -1;
      const controlX = (x+u)/2 + direction*dy*bend/(length||1);
      const controlY = (y+v)/2 - Math.abs(dx)*bend/(length||1);
      const t = ease((time-730)/1600);
      const k = 1-t;
      const headX = k*k*x + 2*k*t*controlX + t*t*u;
      const headY = k*k*y + 2*k*t*controlY + t*t*v;
      ctx.beginPath();
      ctx.moveTo(x,y);
      ctx.quadraticCurveTo(x+t*(controlX-x),y+t*(controlY-y),headX,headY);
      for (const [width,color] of [[5,'#08101f50'], [2,'#b3f1d3']]) {
        ctx.lineWidth = width;
        ctx.strokeStyle = color;
        ctx.stroke();
      }
      if (t>0 && t<1) {
        circle(headX,headY,9,'#a6ffd43a');
        circle(headX,headY,5,'#b8ffe76b');
        circle(headX,headY,2.7,'white');
      }
    }
    function pin([x,y], color, elapsed) {
      const pulse = ease(elapsed/870);
      if (pulse < 1) {
        ctx.globalAlpha = 1-pulse;
        circle(x,y,5+14*pulse,color,1.4);
        ctx.globalAlpha = 1;
      }
      circle(x,y,8,color+'38');
      circle(x,y,4.6,'#101318');
      circle(x,y,3,color);
    }
    if (a && a!==b) pin(origin,'#ffffff',time-125);
    if (visible && (!a || time>=arrival)) pin(exit,'#a6efc8',time-arrival);
    if (time < duration) requestAnimationFrame(next => draw(canvas,land,a,b,next));
  }

  return async (card, session, source, exit) => {
    const canvas = document.createElement('canvas');
    canvas.width = canvas.height = 540;
    canvas.setAttribute('aria-hidden','true');
    const label = document.createElement('div');
    label.className = 'route-label';
    card.append(canvas,label);
    const data = await atlas;
    if (!card.isConnected) return;
    const a = data?.countries[source], b = data?.countries[exit];
    if (session) {
      const key = [session,source,exit].join('/');
      if (lastRoute !== key) {
        lastRoute = key;
        started = performance.now();
      }
      if (a && b) label.textContent = `${a[2]}  →  ${b[2]}`;
      else if (b) label.textContent = `VPN exit  ·  ${b[2]}`;
      else if (a) label.textContent = `Origin  ·  ${a[2]}`;
      else label.textContent = '●  Connected';
      label.title = a && b ? 'Network origin → VPN exit' : 'The route needs both country codes';
    }
    if (data) draw(canvas,data.land,a,b,performance.now());
  };
})();

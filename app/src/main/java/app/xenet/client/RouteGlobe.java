package app.xenet.client;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;

import org.json.*;
import java.io.*;
import java.util.*;

final class RouteGlobe extends View {
    private static final int DURATION = 3200;
    private static final class Location {
        final double lon, lat, x, y, z;
        final String name;

        Location(double longitude, double latitude, String name) {
            lon = Math.toRadians(longitude);
            lat = Math.toRadians(latitude);
            this.name = name;
            x = Math.cos(lat)*Math.cos(lon);
            y = Math.cos(lat)*Math.sin(lon);
            z = Math.sin(lat);
        }
    }

    private static final Map<String, Location> countries = new HashMap<>();
    private static final List<Location[]> land = new ArrayList<>();
    private static final List<Location[]> grid = new ArrayList<>();
    private static final Location DEFAULT_CENTER = new Location(24,28,"");
    private static boolean loaded;

    private static void loadAtlas(Context context) {
        if (loaded) return;
        loaded = true;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                context.getAssets().open("world.json"), "UTF-8"))) {
            JSONObject data = new JSONObject(reader.readLine());
            JSONObject names = data.getJSONObject("countries");
            Iterator<String> keys = names.keys();
            while (keys.hasNext()) {
                String code = keys.next();
                JSONArray value = names.getJSONArray(code);
                countries.put(code, new Location(value.getDouble(0),value.getDouble(1),value.getString(2)));
            }
            // The shared atlas stores coastline tiles in tenths of a degree.
            JSONArray polygons = data.getJSONArray("land");
            for (int i=0; i<polygons.length(); i++) {
                JSONArray coordinates = polygons.getJSONArray(i);
                Location[] ring = new Location[coordinates.length()/2];
                for (int k=0; k<ring.length; k++) {
                    ring[k] = new Location(coordinates.getInt(2*k)/10d, coordinates.getInt(2*k+1)/10d, "");
                }
                land.add(ring);
            }
            for (int lon=-180; lon<180; lon+=30) {
                Location[] meridian = new Location[61];
                for (int i=0;i<61;i++) meridian[i] = new Location(lon,i*3-90,"");
                grid.add(meridian);
            }
            for (int lat=-60;lat<=60;lat+=30) {
                Location[] parallel = new Location[121];
                for (int i=0;i<121;i++) parallel[i] = new Location(i*3,lat,"");
                grid.add(parallel);
            }
        } catch (IOException | JSONException ignored) {
            countries.clear();
            land.clear();
        }
    }

    // Owned by the activity so recycling the subscription row or changing
    // pages never restarts a completed flight.
    static final class Timeline {
        private String key = "";
        private long started;
        private Location from, to;

        void update(Context context, boolean connected, String id, String source, String exit) {
            if (connected) loadAtlas(context);
            String next = connected ? id + "/" + source + "/" + exit : "";
            if (next.equals(key)) return;
            key = next;
            started = SystemClock.uptimeMillis();
            from = connected ? countries.get(source) : null;
            to = connected ? countries.get(exit) : null;
        }
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Shader atmosphere = new RadialGradient(90,90,90,new int[]{
            0x4de1edff,0x14c7deff,0x00c7deff},new float[]{.81f,.87f,1}, Shader.TileMode.CLAMP);
    private final Shader ocean = new RadialGradient(54,27,125,new int[]{
            0xff404650,0xff191d23,0xff090c11}, new float[]{0,.73f,1},Shader.TileMode.CLAMP);
    private final Shader continents = new LinearGradient(64,22,121,152,new int[]{
            0xffbec4cb,0xff797f88,0xff3b4149},null,Shader.TileMode.CLAMP);
    private final Shader edge = new RadialGradient(90,90,76,new int[]{
            0x00121824,0x420b1017,0x50eaf6ff},new float[]{.81f,.96f,1},Shader.TileMode.CLAMP);
    private final Path coast = new Path(), lines = new Path(), trail = new Path();
    private final PointF point = new PointF(), start = new PointF(), end = new PointF();
    private double cos, sin, up, forward;
    private int cameraTime = -1;
    private Location from, to;
    private long started;

    RouteGlobe(Context context) {
        super(context);
        loadAtlas(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    String bind(boolean active, Timeline timeline) {
        Location a = active ? timeline.from : null;
        Location b = active ? timeline.to : null;
        if (from != a || to != b || started != timeline.started) {
            from = a;
            to = b;
            started = timeline.started;
            cameraTime = -1;
            invalidate();
        }
        if (!active || timeline.key.isEmpty()) return "";
        if (a == null && b == null) return "●  Connected";
        if (a == null) return "VPN exit  ·  " + b.name;
        if (b == null) return "Origin  ·  " + a.name;
        return a.name + "  →  " + b.name;
    }

    private static float ease(float t) {
        t = Math.max(0, Math.min(1,t));
        return t*t*(3-2*t);
    }

    private double project(Location place, PointF p) {
        double horizontal = cos*place.x + sin*place.y;
        double depth = forward*horizontal + up*place.z;
        // Project the hidden edge of a coastline tile onto the limb.
        double scale = 76/(depth<0 ? Math.max(.01,Math.sqrt(1-depth*depth)) : 1);
        p.set((float)(90+scale*(cos*place.y-sin*place.x)),
                (float)(90-scale*(forward*place.z-up*horizontal)));
        return depth;
    }

    private void aim(int elapsed) {
        int time = Math.min(2280,elapsed);
        if (cameraTime == time) return;
        cameraTime = time;
        Location origin = from != null ? from : to != null ? to : DEFAULT_CENTER;
        Location exit = to != null ? to : origin;
        double x = origin.x+exit.x, y = origin.y+exit.y, z = origin.z+exit.z;
        double lon = Math.atan2(y,x);
        double lat = Math.atan2(z,Math.hypot(x,y));
        double turn = ease(time/970f);
        double follow = ease((time-650)/1630f);
        double initial = origin.lon - (1-turn)*.83;
        double yaw = initial + Math.atan2(Math.sin(lon-initial),Math.cos(lon-initial))*follow;
        double pitch = (origin.lat-(1-turn)*.18)*(1-follow) + lat*follow;
        cos = Math.cos(yaw);
        sin = Math.sin(yaw);
        up = Math.sin(pitch);
        forward = Math.cos(pitch);

        coast.rewind();
        for (Location[] tile : land) {
            boolean visible = false;
            for (Location p : tile) {
                if (project(p,point)>=0) {
                    visible = true;
                    break;
                }
            }
            if (!visible) continue;
            for (int i=0;i<tile.length;i++) {
                project(tile[i],point);
                if (i==0) coast.moveTo(point.x,point.y);
                else coast.lineTo(point.x,point.y);
            }
            coast.close();
        }
        lines.rewind();
        for (Location[] line : grid) {
            boolean visible = false;
            for (Location p : line) {
                if (project(p,point)<0) {
                    visible = false;
                    continue;
                }
                if (visible) lines.lineTo(point.x,point.y);
                else lines.moveTo(point.x,point.y);
                visible = true;
            }
        }
    }

    private void sphere(Canvas c, float radius, Shader shader) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(shader);
        c.drawCircle(90,90,radius,paint);
        paint.setShader(null);
    }

    private void pin(Canvas c, PointF p, int color, int elapsed) {
        float pulse = ease(elapsed/870f);
        paint.setColor(color);
        if (pulse<1) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.4f);
            paint.setAlpha(Math.round(255*(1-pulse)));
            c.drawCircle(p.x,p.y,5+14*pulse,paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(56);
        c.drawCircle(p.x,p.y,8,paint);
        paint.setColor(0xff101318);
        c.drawCircle(p.x,p.y,4.6f,paint);
        paint.setColor(color);
        c.drawCircle(p.x,p.y,3,paint);
    }

    private void flight(Canvas c, int time) {
        float x=start.x, y=start.y, dx=end.x-x, dy=end.y-y;
        float length = (float)Math.hypot(dx,dy);
        float bend = Math.max(17,Math.min(52,length*.7f));
        float factor = length==0 ? 0 : bend/length;
        float direction = Math.sin(to.lon-from.lon)<0 ? 1 : -1;
        float cx = x+dx/2+direction*dy*factor;
        float cy = y+dy/2-Math.abs(dx)*factor;
        float t = ease((time-730)/1600f), k = 1-t;
        float hx = k*k*x + 2*k*t*cx + t*t*end.x;
        float hy = k*k*y + 2*k*t*cy + t*t*end.y;
        trail.rewind();
        trail.moveTo(x,y);
        trail.quadTo(x+t*(cx-x),y+t*(cy-y),hx,hy);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(5);
        paint.setColor(0x5008101f);
        c.drawPath(trail,paint);
        paint.setStrokeWidth(2);
        paint.setColor(0xffb3f1d3);
        c.drawPath(trail,paint);
        if (t>0 && t<1) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x3aa6ffd4);
            c.drawCircle(hx,hy,9,paint);
            paint.setColor(0x6bb8ffe7);
            c.drawCircle(hx,hy,5,paint);
            paint.setColor(Color.WHITE);
            c.drawCircle(hx,hy,2.7f,paint);
        }
    }

    private boolean motionEnabled() {
        if (Build.VERSION.SDK_INT>=26) return ValueAnimator.areAnimatorsEnabled();
        return Settings.Global.getFloat(getContext().getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE,1)>0;
    }

    @Override protected void onDraw(Canvas c) {
        float scale = Math.min(getWidth(), getHeight())/180f;
        c.translate((getWidth()-180*scale)/2,(getHeight()-180*scale)/2);
        c.scale(scale,scale);
        int time = DURATION;
        if (from!=null && to!=null && motionEnabled()) {
            time = (int)Math.min(DURATION,SystemClock.uptimeMillis()-started);
        }
        aim(time);
        sphere(c,90,atmosphere);
        sphere(c,76,ocean);
        paint.setShader(continents);
        c.drawPath(coast,paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(.55f);
        paint.setColor(0x22ffffff);
        c.drawPath(lines,paint);
        sphere(c,76,edge);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(.85f);
        paint.setColor(0x75ffffff);
        c.drawCircle(90,90,76,paint);

        if (from!=null) project(from,start);
        boolean visible = to!=null && project(to,end)>=-1e-6;
        int arrival = from==to ? 930 : 2330;
        if (from!=null && from!=to) {
            if (to!=null) flight(c,time);
            pin(c,start,Color.WHITE,time-125);
        }
        if (visible && (from==null || time>=arrival)) pin(c,end,0xffa6efc8,time-arrival);
        if (time<DURATION) postInvalidateOnAnimation();
    }
}

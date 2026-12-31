package app.xenet.client;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.widget.FrameLayout;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Offline Black Marble backdrop and animated, country-level VPN route. */
final class RouteMap extends FrameLayout {
    private static final int MINT = 0xffc1ffdd;
    private static final int FLIGHT_MS = 1700, PULSE_MS = 900;
    private static final Map<String,JSONArray> countries = new HashMap<>();
    private static CompletableFuture<Bitmap> atlas;

    // Share the texture between recycled cards. Decode it off the UI thread.
    private static CompletableFuture<Bitmap> nightLights(Context context) {
        if (atlas == null) {
            android.content.res.AssetManager assets = context.getAssets();
            atlas = CompletableFuture.supplyAsync(() -> {
                BitmapFactory.Options options = new BitmapFactory.Options();
                if (Runtime.getRuntime().maxMemory() < 192L*1024*1024) options.inSampleSize = 2;
                try (InputStream stream = assets.open("night.webp")) {
                    return BitmapFactory.decodeStream(stream,null,options);
                } catch (IOException ignored) {
                    return null;
                }
            });
        }
        return atlas;
    }

    // Owned by the activity. Scrolling and rebinding the list must not restart a flight.
    static final class Timeline {
        private String key = "";
        private long started;
        private JSONArray from, to;

        void update(Context context, boolean connected, boolean animate, String id, String origin, String exit) {
            String next = connected ? id + "/" + origin + "/" + exit : "";
            if (next.equals(key)) return;
            if (connected && countries.isEmpty()) {
                try (BufferedReader in = new BufferedReader(new InputStreamReader(
                        context.getAssets().open("world.json"),"UTF-8"))) {
                    JSONObject names = new JSONObject(in.readLine()).getJSONObject("countries");
                    for (Iterator<String> it = names.keys(); it.hasNext();) {
                        String code = it.next();
                        countries.put(code,names.getJSONArray(code));
                    }
                } catch (IOException | JSONException ignored) {
                    // Country info is optional. Do not invent a route.
                }
            }
            key = next;
            started = animate ? SystemClock.uptimeMillis() : 0;
            from = connected ? countries.get(origin) : null;
            to = connected ? countries.get(exit) : null;
        }
    }

    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path route = new Path(), segment = new Path();
    private final PathMeasure measure = new PathMeasure();
    private final float density = getResources().getDisplayMetrics().density;
    private final View actions;
    private final Shader pinGlow;
    private Shader lights, shade, vignette;
    private float left, top, worldWidth;
    private final PointF start = new PointF(), end = new PointF();
    private JSONArray from, to;
    private long started;
    private boolean motion;

    RouteMap(Context context, View toolbar) {
        super(context);
        actions = toolbar;
        pinGlow = new RadialGradient(0,0,16*density,0x9987ffc4,0x0087ffc4,Shader.TileMode.CLAMP);
        setClipToOutline(true);
        setWillNotDraw(false);
        nightLights(context).thenAccept(image -> post(() -> {
            if (image == null) return;
            lights = new BitmapShader(image,Shader.TileMode.REPEAT,Shader.TileMode.CLAMP);
            textureScale = 1f/image.getWidth();
            positionTexture();
            invalidate();
        }));
    }

    String bind(boolean active, Timeline timeline) {
        JSONArray a = active ? timeline.from : null, b = active ? timeline.to : null;
        if (from != a || to != b || started != timeline.started) {
            from = a;
            to = b;
            started = timeline.started;
            motion = started != 0 && (Build.VERSION.SDK_INT>=26 ? ValueAnimator.areAnimatorsEnabled()
                : Settings.Global.getFloat(getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE,1)>0);
            requestLayout();
            invalidate();
        }
        if (!active || timeline.key.isEmpty()) return "";
        if (a == null && b == null) return "●  Connected";
        if (a == null) return "VPN exit  ·  " + b.optString(2);
        if (b == null) return "Origin  ·  " + a.optString(2);
        return a.optString(2)+"  →  "+b.optString(2);
    }

    private float textureScale;
    private void positionTexture() {
        if (lights == null || worldWidth == 0) return;
        Matrix matrix = new Matrix();
        matrix.setScale(worldWidth*textureScale,worldWidth*textureScale);
        matrix.postTranslate(left,top);
        lights.setLocalMatrix(matrix);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed,l,t,r,b);
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        int body = h - (actions.getVisibility()==GONE ? 0 : actions.getHeight());
        // Match route-map.js: equirectangular projection on the shortest longitude span.
        JSONArray origin = from != null ? from : to;
        double lon = origin == null ? 32 : origin.optDouble(0);
        double lat = origin == null ? 42 : origin.optDouble(1);
        double deltaLon = to == null ? 0 : (to.optDouble(0)-lon+540)%360-180;
        double deltaLat = to == null ? 0 : to.optDouble(1)-lat;
        float scale = (float)Math.min(.38*w/Math.max(37,Math.abs(deltaLon)),
                                      .445*body/Math.max(17,Math.abs(deltaLat)));
        float cx = .695f*w, cy = .482f*body;
        worldWidth = 360*scale;
        left = cx-(float)(180+lon+deltaLon/2)*scale;
        top = cy-(float)(90-lat-deltaLat/2)*scale;
        positionTexture();
        shade = new LinearGradient(0,0,w,0,new int[]{Color.BLACK,0xee000000,0xaa000000,0},
            new float[]{0,.21f,.34f,.52f},Shader.TileMode.CLAMP);
        vignette = new LinearGradient(0,h,0,.58f*h,0x99000000,0,Shader.TileMode.CLAMP);
        float dx = (float)deltaLon*scale, dy = -(float)deltaLat*scale;
        start.set(cx-dx/2,cy-dy/2);
        end.set(cx+dx/2,cy+dy/2);
        float bend = Math.abs(dx)<Math.abs(dy) ? .26f*dy : 0;
        route.rewind();
        route.moveTo(start.x,start.y);
        route.cubicTo(start.x+.45f*dx+bend,start.y,end.x-.45f*dx-bend,end.y,end.x,end.y);
        measure.setPath(route,false);
    }

    private void stroke(Canvas canvas,float width,int color) {
        brush.setStrokeWidth(width*density);
        brush.setColor(color);
        canvas.drawPath(segment,brush);
    }

    private void pin(Canvas canvas,PointF p,float pulse) {
        brush.setStyle(Paint.Style.FILL);
        brush.setShader(pinGlow);
        canvas.save();
        canvas.translate(p.x,p.y);
        canvas.drawCircle(0,0,16*density,brush);
        canvas.restore();
        brush.setShader(null);
        brush.setColor(MINT);
        canvas.drawCircle(p.x,p.y,3.4f*density,brush);
        brush.setStyle(Paint.Style.STROKE);
        brush.setStrokeWidth(.8f*density);
        for (int i=0; i<RINGS.length; i++) {
            brush.setAlpha(OPACITY[i]);
            canvas.drawCircle(p.x,p.y,(RINGS[i]+(i==0?0:5*pulse))*density,brush);
        }
        brush.setAlpha(255);
    }

    private static final float[] RINGS = {5.5f,8.4f,12.6f,17.6f};
    private static final int[] OPACITY = {230,140,82,51};

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (shade == null) return;
        brush.setStyle(Paint.Style.FILL);
        if (lights != null) {
            brush.setShader(lights);
            canvas.drawRect(0,Math.max(0,top),getWidth(),Math.min(getHeight(),top+worldWidth/2),brush);
        }
        brush.setShader(shade);
        canvas.drawRect(0,0,getWidth(),getHeight(),brush);
        brush.setShader(vignette);
        canvas.drawRect(0,0,getWidth(),getHeight(),brush);
        brush.setShader(null);
        if (from==null && to==null) return;
        boolean flight = from!=null && to!=null && from!=to;
        int arrival = flight ? FLIGHT_MS : 0;
        int duration = arrival+PULSE_MS;
        long ms = motion ? Math.min(duration,SystemClock.uptimeMillis()-started) : duration;
        if (flight) {
            float t = Math.min(1,ms/(float)FLIGHT_MS);
            segment.rewind();
            measure.getSegment(0,measure.getLength()*t*t*(3-2*t),segment,true);
            brush.setStyle(Paint.Style.STROKE);
            brush.setStrokeCap(Paint.Cap.ROUND);
            stroke(canvas,10,0x117dffb4);
            stroke(canvas,6,0x248bffbf);
            stroke(canvas,3,0x6691f8be);
            stroke(canvas,1.45f,MINT);
            pin(canvas,start,0);
        }
        if (ms>=arrival) pin(canvas,end,(float)Math.sin(Math.PI*(ms-arrival)/PULSE_MS));
        if (ms<duration) postInvalidateOnAnimation();
    }
}

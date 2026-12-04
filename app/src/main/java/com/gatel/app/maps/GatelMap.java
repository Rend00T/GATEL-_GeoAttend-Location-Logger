package com.gatel.app.maps;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.gatel.app.models.LocationPoint;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.osmdroid.config.Configuration;
import org.osmdroid.events.MapEventsReceiver;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.MapEventsOverlay;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;
import org.osmdroid.views.overlay.Polyline;

public final class GatelMap extends LinearLayout {
    private final MapView map;
    private Marker choice;
    private Polygon circle;
    private int radius;
    private GeoPoint selected;
    private final List<org.osmdroid.views.overlay.Overlay> routeOverlays = new ArrayList<>();

    public GatelMap(Context context, GeoPoint center) {
        super(context);
        setOrientation(VERTICAL);
        Configuration.getInstance().setUserAgentValue("GATEL/3.0 (com.gatel.app; Android academic attendance)");
        File base = new File(context.getCacheDir(), "osm");
        Configuration.getInstance().setOsmdroidBasePath(base);
        Configuration.getInstance().setOsmdroidTileCache(new File(base, "tiles"));
        map = new MapView(context);
        map.setTileSource(new XYTileSource("GATEL Standard",0,19,256,".png",
                new String[]{"https://tile.openstreetmap.org/"}, "© OpenStreetMap contributors"));
        map.setMultiTouchControls(true);
        map.getController().setZoom(16.0);
        map.getController().setCenter(center);
        map.setBackgroundColor(0xffe8efec);
        addView(map, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        TextView notice = new TextView(context);
        notice.setText("© OpenStreetMap contributors · Jika tile kosong, koordinat tetap tersedia");
        notice.setTextSize(12);
        notice.setMinHeight((int)(48 * getResources().getDisplayMetrics().density));
        notice.setGravity(android.view.Gravity.CENTER_VERTICAL);
        notice.setOnClickListener(v -> {
            Intent attribution = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.openstreetmap.org/copyright"));
            try { context.startActivity(attribution); } catch (android.content.ActivityNotFoundException ignored) { }
        });
        addView(notice, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        map.onResume();
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN && getParent() != null)
            getParent().requestDisallowInterceptTouchEvent(true);
        return super.onInterceptTouchEvent(event);
    }

    public void pause() { map.onPause(); }
    public void resume() { map.onResume(); }
    public void dispose() { map.onPause(); map.onDetach(); }
    public void center(GeoPoint point) { map.getController().animateTo(point); }

    public Marker marker(GeoPoint point, String title) {
        Marker marker = new Marker(map);
        marker.setPosition(point);
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        marker.setTitle(title);
        map.getOverlays().add(marker);
        map.invalidate();
        return marker;
    }

    public void geofence(GeoPoint center, int radius) {
        Polygon ring = new Polygon(map);
        ring.setPoints(Polygon.pointsAsCircle(center, radius));
        ring.getFillPaint().setColor(0x4010b981);
        ring.getOutlinePaint().setColor(0xff0d6256);
        ring.getOutlinePaint().setStrokeWidth(3);
        map.getOverlays().add(ring);
        map.invalidate();
    }

    public void select(GeoPoint start, int meters, java.util.function.Consumer<GeoPoint> callback) {
        selected = start;
        radius = meters;
        circle = new Polygon(map);
        circle.getFillPaint().setColor(0x4010b981);
        circle.getOutlinePaint().setColor(0xff0d6256);
        map.getOverlays().add(new MapEventsOverlay(new MapEventsReceiver() {
            @Override public boolean singleTapConfirmedHelper(GeoPoint point) {
                position(point); callback.accept(point); return true;
            }
            @Override public boolean longPressHelper(GeoPoint point) { return false; }
        }));
        map.getOverlays().add(circle);
        choice = new Marker(map);
        choice.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        choice.setDraggable(true);
        choice.setOnMarkerDragListener(new Marker.OnMarkerDragListener() {
            @Override public void onMarkerDragStart(Marker marker) { }
            @Override public void onMarkerDrag(Marker marker) { position(marker.getPosition()); }
            @Override public void onMarkerDragEnd(Marker marker) { position(marker.getPosition()); callback.accept(selected); }
        });
        map.getOverlays().add(choice);
        position(start);
    }

    public void radius(int meters) { radius = meters; if (selected != null) position(selected); }
    public void position(GeoPoint point) {
        selected = point;
        if (choice == null) return;
        choice.setPosition(point);
        circle.setPoints(Polygon.pointsAsCircle(point, radius));
        map.invalidate();
    }

    public void route(List<LocationPoint> samples, boolean finished, boolean fit) {
        map.getOverlays().removeAll(routeOverlays);
        routeOverlays.clear();
        if (samples.isEmpty()) return;
        ArrayList<GeoPoint> all = new ArrayList<>(), segment = new ArrayList<>();
        long segmentId = samples.get(0).segment();
        for (LocationPoint point : samples) {
            if (segmentId != point.segment()) {
                line(segment);
                segment = new ArrayList<>();
                segmentId = point.segment();
            }
            GeoPoint coordinate = new GeoPoint(point.latitude(), point.longitude());
            all.add(coordinate);
            segment.add(coordinate);
        }
        line(segment);
        routeOverlays.add(marker(all.get(0),"Awal rute"));
        if (all.size() > 1) routeOverlays.add(marker(all.get(all.size() - 1),finished ? "Akhir rute" : "Titik terakhir"));
        if (!fit) return;
        BoundingBox bounds = BoundingBox.fromGeoPoints(all);
        if (all.size() == 1 || bounds.getLatitudeSpan() == 0 && bounds.getLongitudeSpan() == 0)
            map.getController().setCenter(all.get(0));
        else map.post(() -> { if (isAttachedToWindow()) map.zoomToBoundingBox(bounds, false, 48); });
    }

    private void line(List<GeoPoint> segment) {
        if (segment.size() < 2) return;
        Polyline line = new Polyline(map);
        line.getOutlinePaint().setColor(0xff0d6256);
        line.getOutlinePaint().setStrokeWidth(8);
        line.setPoints(segment);
        map.getOverlays().add(line);
        routeOverlays.add(line);
    }
}
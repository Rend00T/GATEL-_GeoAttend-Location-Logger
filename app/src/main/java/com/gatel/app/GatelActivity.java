package com.gatel.app;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.gatel.app.databinding.ActivityMainBinding;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.gatel.app.database.DatabaseHelper;
import com.gatel.app.database.LegacyMigration;
import com.gatel.app.models.*;
import com.gatel.app.providers.DemoVerification;
import com.gatel.app.location.FusedPosition;
import com.gatel.app.location.GeofenceValidator;
import com.gatel.app.maps.GatelMap;
import com.gatel.app.media.AttendancePhotoStore;
import com.gatel.app.camera.CameraController;
import com.gatel.app.ai.FaceEvidence;
import com.gatel.app.ai.FaceValidationPolicy;
import androidx.camera.view.PreviewView;
import com.gatel.app.models.SensorSnapshot.Type;
import com.gatel.app.models.SensorSnapshot.State;
import com.gatel.app.sensors.SensorController;
import com.gatel.app.sensors.SensorPolicies;
import java.util.EnumSet;
import java.util.EnumMap;
import org.osmdroid.util.GeoPoint;
import com.gatel.app.repositories.OperationalRepository;
import com.gatel.app.repositories.SQLiteOperations;
import com.gatel.app.services.AuthService;
import com.gatel.app.services.AttendancePolicy;
import com.gatel.app.services.ReportCsv;
import com.gatel.app.session.SessionManager;
import java.util.List;
import java.util.Collections;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.io.File;
import java.io.IOException;

public abstract class GatelActivity extends AppCompatActivity {
    protected abstract boolean isAuthenticationHost();

    private static final String ITS = "Departemen Teknologi Informasi ITS";
    private static final String[] GPS = {"Dalam radius", "Di luar radius", "Mencari GPS",
            "Akurasi rendah", "GPS tidak tersedia", "Izin lokasi ditolak"};
    private static final String[] FACE = {"Satu wajah terdeteksi", "Tidak ada wajah", "Beberapa wajah",
            "Pencahayaan kurang", "Perangkat tidak stabil", "Memproses gambar"};
    private static final String[] SENSORS = {"Akselerometer", "Sensor cahaya", "Sensor jarak", "Giroskop"};
    private static final String[] CATEGORIES = {"Survei", "Pemeriksaan", "Pemeliharaan", "Dokumentasi", "Lainnya"};
    private static final Locale INDONESIA = Locale.forLanguageTag("id-ID");
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Map<String, String> titles = new LinkedHashMap<>();
    private final ArrayList<String> stack = new ArrayList<>();
    private final ArrayList<TextView> live = new ArrayList<>();
    private ActivityMainBinding ui;
    private LinearLayout body;
    private static final ExecutorService DATA = Executors.newSingleThreadExecutor();
    private SessionManager store;
    private SensorController sensors;
    private SensorPolicies.LightThemePolicy lightTheme;
    private boolean sensorForeground;
    private long shakeHandled;
    private long gpsRequestedAt;
    private final com.gatel.app.ui.AttendancePresentation.LocationVisit locationVisit=
            new com.gatel.app.ui.AttendancePresentation.LocationVisit();
    private Runnable updateLocationStatus;
    private org.osmdroid.views.overlay.Marker validationMarker;
    private final EnumMap<Type,TextView> sensorReadings=new EnumMap<>(Type.class);
    private final EnumMap<Type,String> frozenReadings=new EnumMap<>(Type.class);
    private final EnumMap<Type,List<SensorSnapshot>> frozenCharts=new EnumMap<>(Type.class);
    private TextView sensorSummary;
    private TextView captureGuidance;
    private SensorChart.Feed chartFeed;
    private Type chartType;
    private Type unavailableType;
    private List<SensorSnapshot> capturedSensors=Collections.emptyList();
    private int sensorTicks;
    private final AtomicBoolean sensorHistoryWarningShown=new AtomicBoolean();
    private final Runnable sensorRefresh=new Runnable() {
        @Override public void run() {
            if (!sensorForeground) return;
            sensors.tick();
            updateSensorViews();
            if (++sensorTicks%2==0 && chartFeed!=null && (monitoring || !screen.startsWith("F")))
                chartFeed.update(sensors.history(chartType),sensors.capability(chartType).range());
            if (screen.equals("C02") && !attemptDemo() && shakeEnabled() && sensors.lastShakeAt()>shakeHandled) {
                shakeHandled=sensors.lastShakeAt();
                refreshGps(true);
            }
            updateAutoTheme();
            clock.postDelayed(this,250);
        }
    };
    private FusedPosition position;
    private GatelMap operationalMap;
    private LocationFix lastFix;
    private LocationFix attemptFix;
    private String locationMessage = "";
    private String attemptId;
    private long attemptStarted;
    private volatile boolean visible;
    private Runnable permissionGranted;
    private androidx.activity.result.ActivityResultLauncher<String[]> locationPermission;
    private AuthService auth;
    private OperationalRepository repository;
    private OperationalRepository.Snapshot snapshot = new OperationalRepository.Snapshot(
            null, Collections.emptyList(), Collections.emptyList(), Collections.emptyList(), 0);
    private boolean busy;
    private long locationId = -1;
    private FaceEvidence verifiedFace;
    private AttendancePhotoStore photos;
    private CameraController cameraController;
    private androidx.activity.result.ActivityResultLauncher<String> cameraPermission;
    private androidx.activity.result.ActivityResultLauncher<android.net.Uri> activityCamera;
    private android.net.Uri pendingActivityCameraUri;
    private String pendingActivityCameraFile;
    private long expectedAttendance = -1;
    private String screen = "A01";
    private boolean initialAdminAvailable;
    private String role = "";
    private String historyFilter = "Semua";
    private String reportPeriod = "Bulan ini";
    private boolean checkout;
    private boolean monitoring = true;
    private long selected = -1;
    private int gps;
    private int face;
    private String pendingCsv;
    private long pendingCsvOwner;
    private String selectedActivityImage;
    private long selectedActivityPhotoAddedAt;
    private String selectedProfileImage;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            for (TextView view : live) {
                String tag = String.valueOf(view.getTag());
                int index = tag.startsWith("sensor") ? Integer.parseInt(tag.substring(6)) : -1;
                if ("journey".equals(tag)) {
                    Attendance current=active();
                    if (current!=null) view.setText(routeMetrics(current));
                } else view.setText(index < 0 ? sessionText() : sensorValue(index));
            }
            clock.postDelayed(this, 1000);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        store = new SessionManager(this);
        sensors = new SensorController(this);
        String priorShade=store.read("auto_shade_"+(sensorDemo()?"DEMO":"REAL"),"system");
        lightTheme=new SensorPolicies.LightThemePolicy(priorShade.equals("system")?null:priorShade.equals("dark"));
        position = new FusedPosition(this);
        locationPermission = registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
                results -> {
                    Runnable accepted = permissionGranted;
                    permissionGranted = null;
                    if (visible && fineLocation() && accepted != null) accepted.run();
                    else if (visible) {
                        if ("C02".equals(screen) && snapshot.user()!=null) finishLocationFix(attemptId,snapshot.user().id,null);
                        message("Lokasi presisi diperlukan. Periksa izin di Pengaturan Android.");
                    }
                });
        auth = new AuthService(this, store);
        repository = new SQLiteOperations(this, auth);
        sensors.onHistorySample(sample -> DATA.execute(() -> {
            try { repository.recordSensorHistory(sample); }
            catch (RuntimeException failure) {
                if (sensorHistoryWarningShown.compareAndSet(false,true)) {
                    android.util.Log.e("GatelActivity","Could not save sensor history",failure);
                    runOnUiThread(() -> {
                        if (!isDestroyed() && !isFinishing()) message("Riwayat sensor tidak dapat disimpan.");
                    });
                }
            }
        }));
        photos = new AttendancePhotoStore(this);
        cameraController = new CameraController(this,this,photos);
        cameraPermission=registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
                granted -> { if (screen.equals("C04") && !isFinishing()) render(); });
        activityCamera=registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.TakePicture(),
                captured -> {
                    android.net.Uri uri=pendingActivityCameraUri;
                    if (captured && uri!=null) {
                        selectedActivityImage=uri.toString();
                        selectedActivityPhotoAddedAt=System.currentTimeMillis();
                        pendingActivityCameraUri=null;
                        pendingActivityCameraFile=null;
                        updateActivityPhotoStatus();
                    } else discardPendingActivityPhoto();
                });
        String[] ids = getResources().getStringArray(R.array.screen_ids);
        String[] names = getResources().getStringArray(R.array.screen_titles);
        for (int i = 0; i < ids.length; i++) titles.put(ids[i], names[i]);
        if (state != null) {
            screen = state.getString("screen", "A01");
            ArrayList<String> previous = state.getStringArrayList("stack");
            if (previous != null) stack.addAll(previous);
            selected = state.getLong("selected", -1);
            locationId = state.getLong("locationId", -1);
            expectedAttendance = state.getLong("expectedAttendance", -1);
            gps = state.getInt("gps");
            face = state.getInt("face"); monitoring = state.getBoolean("monitoring", true); historyFilter = state.getString("filter", "Semua"); reportPeriod = state.getString("period", "Bulan ini");
            checkout = state.getBoolean("checkout");
            pendingCsv = state.getString("csv");
            pendingCsvOwner = state.getLong("csvOwner");
            selectedActivityImage = state.getString("activityImage");
            selectedActivityPhotoAddedAt = state.getLong("activityPhotoAddedAt");
            selectedProfileImage = state.getString("profileImage");
            String pendingUri=state.getString("activityCameraUri");
            pendingActivityCameraUri=pendingUri==null?null:android.net.Uri.parse(pendingUri);
            pendingActivityCameraFile=state.getString("activityCameraFile");
        }
        ui = ActivityMainBinding.inflate(getLayoutInflater());
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setNavigationBarColor(android.graphics.Color.TRANSPARENT);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            getWindow().setNavigationBarContrastEnforced(false);
        }
        setContentView(ui.getRoot());
        boolean dark = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        androidx.core.view.WindowInsetsControllerCompat barsController =
                androidx.core.view.WindowCompat.getInsetsController(getWindow(), ui.getRoot());
        barsController.setAppearanceLightStatusBars(!dark);
        barsController.setAppearanceLightNavigationBars(!dark);
        ui.navigation.setItemActiveIndicatorColor(android.content.res.ColorStateList.valueOf(color(R.color.accent)));
        int[][] navStates = {{android.R.attr.state_checked}, {}};
        int[] navIcons = {color(R.color.brand), color(R.color.muted)};
        ui.navigation.setItemIconTintList(new android.content.res.ColorStateList(navStates, navIcons));
        ui.navigation.setItemTextColor(new android.content.res.ColorStateList(navStates,
                new int[]{color(R.color.ink), color(R.color.muted)}));
        ViewCompat.setOnApplyWindowInsetsListener(ui.getRoot(), (v, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            androidx.core.graphics.Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            boolean imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, imeVisible ? ime.bottom : 0);
            ui.navigationContainer.setPadding(0, 0, 0, imeVisible ? 0 : bars.bottom);
            return insets;
        });
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { back(); }
        });
        applyTheme(store.read("theme", "Sistem"));
    }

    @Override protected void onPostCreate(Bundle state) {
        super.onPostCreate(state);
        String restoredScreen = screen;
        screen = "A01";
        render();
        runData(() -> {
            android.database.sqlite.SQLiteDatabase db = DatabaseHelper.get(this).getWritableDatabase();
            LegacyMigration.run(this, db, store);
            db.beginTransaction();
            try { DemoAccounts.seed(db); db.setTransactionSuccessful(); }
            finally { db.endTransaction(); }
            initialAdminAvailable = com.gatel.app.services.InitialAdminSetup.available(db);
            repository.recoverTracking();
            repository.reconcilePhotos();
        }, () -> {
            if (isAuthenticationHost()) {
                root(role.isEmpty() ? ("yes".equals(store.read("intro", "")) ? "A05" : "A02") : home());
            } else if (role.isEmpty()) root("A05");
            else {
                boolean sameUser = state != null && state.getLong("owner") == snapshot.user().id;
                String route = sameUser ? restoredScreen : getIntent().getStringExtra("destination");
                if (!sameUser) { stack.clear(); selected = -1; pendingCsv = null; }
                if ("C03".equals(route) || "C04".equals(route) || "C05".equals(route)) route = "C02";
                if ("C02".equals(route)) resetAttempt(checkout,locationId,expectedAttendance);
                if (route == null || !allowed(route) || route.equals("A01")) route = home();
                screen = route;
                render();
            }
        });
    }

    private void runData(Runnable work, Runnable success) {
        if (busy) return;
        busy = true;
        DATA.execute(() -> {
            OperationalRepository.Snapshot data = null;
            String error = null;
            try { work.run(); data = repository.snapshot(); }
            catch (IllegalArgumentException rejected) { error = rejected.getMessage(); }
            catch (RuntimeException failure) { error = "Data lokal tidak dapat diproses. Coba kembali."; }
            OperationalRepository.Snapshot result = data;
            String feedback = error;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                busy = false;
                if (feedback != null) { message(feedback); return; }
                snapshot = result;
                role = result.user() == null ? "" : result.user().role;
                success.run();
            });
        });
    }

    private boolean allowed(String route) {
        if (!titles.containsKey(route)) return false;
        char module = route.charAt(0);
        if (module == 'A') return !route.equals("A07") || role.equals("worker");
        if (role.isEmpty()) return false;
        if (module == 'I') return role.equals("admin");
        return !role.equals("admin") || module == 'H' || module == 'F' || route.equals("G04");
    }

    private Attendance active() {
        for (Attendance item : snapshot.attendances()) if (item.active() && item.userId() == snapshot.user().id) return item;
        return null;
    }

    private Attendance lastCompleted() {
        for (Attendance item : snapshot.attendances()) if (item.status().equals("COMPLETED")) return item;
        return null;
    }

    private Attendance attendance(long id) {
        for (Attendance item : snapshot.attendances()) if (item.id() == id) return item;
        return null;
    }

    private AttendanceLocation site(long id) {
        for (AttendanceLocation item : snapshot.locations()) if (item.id() == id) return item;
        return null;
    }

    private FieldActivity activity(long id) {
        for (FieldActivity item : snapshot.activities()) if (item.id() == id) return item;
        return null;
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("screen", screen);
        state.putStringArrayList("stack", stack);
        state.putLong("selected", selected);
        state.putLong("locationId", locationId);
        state.putLong("expectedAttendance", expectedAttendance);
        state.putLong("owner", snapshot.user() == null ? 0 : snapshot.user().id);
        state.putInt("gps", gps);
        state.putInt("face", face); state.putBoolean("monitoring", monitoring); state.putString("filter", historyFilter); state.putString("period", reportPeriod);
        state.putBoolean("checkout", checkout);
        state.putString("csv", pendingCsv);
        state.putLong("csvOwner", pendingCsvOwner);
        state.putString("activityImage", selectedActivityImage);
        state.putLong("activityPhotoAddedAt",selectedActivityPhotoAddedAt);
        state.putString("profileImage", selectedProfileImage);
        state.putString("activityCameraUri", pendingActivityCameraUri==null?null:pendingActivityCameraUri.toString());
        state.putString("activityCameraFile", pendingActivityCameraFile);
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        if (operationalMap != null) operationalMap.resume();
        if (ui != null) clock.post(tick);
    }

    @Override protected void onResume() {
        super.onResume();
        sensorForeground=true;
        subscriptions();
        scheduleAutomaticFix();
        if ("C02".equals(screen) && updateLocationStatus!=null) updateLocationStatus.run();
        if (screen.equals("C04") && cameraController.state()==CameraController.State.IDLE) render();
        clock.post(sensorRefresh);
    }

    @Override protected void onPause() {
        sensorForeground=false;
        cameraController.release();
        clock.removeCallbacks(sensorRefresh);
        sensors.stop();
        String shade=store.read("auto_shade_"+(sensorDemo()?"DEMO":"REAL"),"system");
        lightTheme=new SensorPolicies.LightThemePolicy(shade.equals("system")?null:shade.equals("dark"));
        super.onPause();
    }

    @Override protected void onDestroy() {
        cameraController.release();
        if (!busy) discardSelfie();
        super.onDestroy();
    }

    @Override protected void onStop() {
        visible = false;
        permissionGranted = null;
        position.cancelFix();
        if ("C02".equals(screen)) {
            gpsRequestedAt=0;
            locationMessage="";
        }
        position.stop();
        if (operationalMap != null) operationalMap.pause();
        Attendance open = active();
        if (open != null) {
            DATA.execute(() -> {
                try {
                    OperationalRepository.Snapshot current = repository.snapshot();
                    for (Attendance item : current.attendances()) {
                        if (item.id() == open.id() && item.active() && item.tracking().equals("running")) {
                            repository.tracking("paused",item.interval()); break;
                        }
                    }
                    OperationalRepository.Snapshot next = repository.snapshot();
                    runOnUiThread(() -> {
                        if (!isDestroyed() && !busy && next.user() != null && snapshot.user() != null
                                && next.user().id == snapshot.user().id) {
                            snapshot = next;
                            if (visible) render();
                        }
                    });
                } catch (RuntimeException ignored) { }
            });
        }
        clock.removeCallbacks(tick);
        super.onStop();
    }

    private int dp(float value) { return Math.round(getResources().getDisplayMetrics().density * value); }
    private int color(int id) { return getColor(id); }
    private void go(String next) {
        if (busy || !allowed(next)) return;
        if (next.equals("E02") || next.equals("E04")) {
            selectedActivityImage = null;
            selectedActivityPhotoAddedAt = 0;
        }
        if (next.equals("H02")) selectedProfileImage = null;
        stack.add(screen);
        screen = next;
        render();
    }
    private void root(String next) {
        boolean needsAuthenticationHost = next.startsWith("A") && !next.equals("A07");
        if (needsAuthenticationHost != isAuthenticationHost()) {
            openHost(needsAuthenticationHost, next);
            return;
        }
        stack.clear();
        screen = next;
        render();
    }

    private void openHost(boolean authentication, String destination) {
        Class<? extends GatelActivity> host = authentication ? AuthActivity.class : MainActivity.class;
        startActivity(new Intent(this, host).putExtra("destination", destination)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }
    private void back() {
        if (busy) return;
        if (screen.equals("C05") || screen.equals("C04")) discardSelfie();
        if (!stack.isEmpty()) { screen = stack.remove(stack.size() - 1); render(); }
        else if (!role.isEmpty() && !screen.equals(home())) root(home());
        else if (screen.equals("A03") || screen.equals("A04")) root("A02");
        else finish();
    }

    private String home() {
        if (role.equals("admin")) return "I01";
        if (active() != null) return "B02";
        return completedToday() != null ? "B03" : "B01";
    }

    private String tracker() {
        Attendance open = active();
        return open != null && open.tracking().equals("paused") ? "D03" : "D02";
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setLineSpacing(dp(2), 1f);
        if (bold && size >= 20) label.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(this, R.font.poppins_semibold));
        else if (bold) label.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        return label;
    }

    private void append(LinearLayout parent, View view, int height, int gap) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, height);
        params.bottomMargin = dp(gap);
        parent.addView(view, params);
    }

    private void line(String value) { append(body, text(value, 15, color(R.color.muted), false), -2, 10); }
    private void heading(String value) { append(body, text(value, 22, color(R.color.ink), true), -2, 12); }

    private LinearLayout panel(int fill) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(16), dp(18), dp(16));
        GradientDrawable background = new GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(dp(20));
        background.setStroke(dp(1), color(R.color.line));
        append(body, box, -2, 12);
        box.setBackground(background);
        return box;
    }

    private void card(String title, String info) {
        LinearLayout box = panel(color(R.color.surface));
        append(box, text(title, 18, color(R.color.ink), true), -2, 6);
        append(box, text(info, 14, color(R.color.muted), false), -2, 0);
    }

    private FieldGraphic graphic(String kind) {
        FieldGraphic graphic = new FieldGraphic(this, kind);
        append(body, graphic, dp(196), 14);
        return graphic;
    }

    private MaterialButton action(String label, boolean primary, Runnable click) {
        return actionIn(body, label, primary, click);
    }

    private MaterialButton actionIn(LinearLayout parent, String label, boolean primary, Runnable click) {
        MaterialButton button = new MaterialButton(this, null,
                primary ? com.google.android.material.R.attr.materialButtonStyle
                        : com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setText(label);
        button.setAllCaps(false);
        button.setMinHeight(getResources().getDimensionPixelSize(R.dimen.touch_target));
        button.setCornerRadius(dp(14));
        button.setInsetTop(0);
        button.setInsetBottom(0);
        if (primary) {
            int[][] enabledStates={{-android.R.attr.state_enabled},{}};
            button.setBackgroundTintList(new android.content.res.ColorStateList(enabledStates,
                    new int[]{color(R.color.surface),color(R.color.brand)}));
            button.setTextColor(new android.content.res.ColorStateList(enabledStates,
                    new int[]{color(R.color.muted),0xffffffff}));
        } else {
            button.setTextColor(color(R.color.ink));
        }
        button.setOnClickListener(v -> { if (!busy) click.run(); });
        append(parent, button, -2, 6);
        return button;
    }

    private MaterialButton dangerAction(String label, Runnable click) {
        MaterialButton button=action(label,true,click);
        int[][] enabledStates={{-android.R.attr.state_enabled},{}};
        button.setBackgroundTintList(new android.content.res.ColorStateList(enabledStates,
                new int[]{color(R.color.surface),color(R.color.error)}));
        button.setTextColor(new android.content.res.ColorStateList(enabledStates,
                new int[]{color(R.color.muted),0xffffffff}));
        return button;
    }

    private LinearLayout disclosure(String label) {
        return disclosure(label,() -> {});
    }

    private LinearLayout disclosure(String label,Runnable onFirstOpen) {
        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setVisibility(View.GONE);
        boolean[] opened={false};
        MaterialButton toggle=action(getString(R.string.disclosure_show,label),false,() -> {
            boolean show=content.getVisibility()!=View.VISIBLE;
            content.setVisibility(show?View.VISIBLE:View.GONE);
            MaterialButton button=content.getTag() instanceof MaterialButton ? (MaterialButton) content.getTag() : null;
            if (button!=null) button.setText(getString(show?R.string.disclosure_hide:R.string.disclosure_show,label));
            if (show && !opened[0]) { opened[0]=true; onFirstOpen.run(); }
        });
        content.setTag(toggle);
        append(body,content,-2,4);
        return content;
    }

    private void link(String label, String target) { action(label, false, () -> go(target)); }
    private void message(String value) { Snackbar.make(ui.getRoot(), value, Snackbar.LENGTH_SHORT).show(); }

    private EditText input(String label, String initial, int type) {
        com.google.android.material.textfield.TextInputLayout field =
                new com.google.android.material.textfield.TextInputLayout(this, null,
                        com.google.android.material.R.attr.textInputOutlinedStyle);
        field.setHint(label);
        if (type == (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD))
            field.setEndIconMode(com.google.android.material.textfield.TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        com.google.android.material.textfield.TextInputEditText edit =
                new com.google.android.material.textfield.TextInputEditText(field.getContext());
        edit.setInputType(type);
        edit.setText(initial);
        field.addView(edit);
        append(body, field, -2, 10);
        return edit;
    }

    private EditText input(String label, String initial) { return input(label, initial, InputType.TYPE_CLASS_TEXT); }
    private String value(EditText field) { return field.getText().toString().trim(); }
    private boolean required(EditText field) {
        if (!value(field).isEmpty()) return true;
        field.setError("Kolom ini wajib diisi");
        field.requestFocus();
        return false;
    }

    private void choose(String title, String[] options, java.util.function.IntConsumer selectedOption) {
        new MaterialAlertDialogBuilder(this).setTitle(title).setItems(options, (dialog, i) -> selectedOption.accept(i))
                .setNegativeButton("Batal", null).show();
    }

    private void confirm(String title, String detail, String positive, Runnable accepted) {
        new MaterialAlertDialogBuilder(this).setTitle(title).setMessage(detail).setNegativeButton("Batal", null)
                .setPositiveButton(positive, (dialog, which) -> accepted.run()).show();
    }

    private void navigation() {
        String[] targets = role.equals("admin")
                ? new String[]{"I01", "I02", "I05", "H01"}
                : new String[]{home(), "E01", "G01", "H01"};
        String[] labels = role.equals("admin")
                ? new String[]{"Dasbor", "Lokasi", "Presensi", "Profil"}
                : new String[]{"Beranda", "Aktivitas", "Riwayat", "Profil"};
        int[] icons = role.equals("admin")
                ? new int[]{R.drawable.ic_home,R.drawable.ic_map,R.drawable.ic_history,R.drawable.ic_profile}
                : new int[]{R.drawable.ic_home,R.drawable.ic_activity,R.drawable.ic_history,R.drawable.ic_profile};
        ui.navigation.getMenu().clear();
        int active = -1;
        for (int i = 0; i < targets.length; i++) {
            ui.navigation.getMenu().add(0, 100 + i, i, labels[i]).setIcon(
                    icons[i]);
            if (targets[i].equals(screen)) active = i;
        }
        ui.navigation.setVisibility(active < 0 ? View.GONE : View.VISIBLE);
        ui.navigationContainer.setVisibility(active < 0 ? View.GONE : View.VISIBLE);
        if (active >= 0) ui.navigation.getMenu().findItem(100 + active).setChecked(true);
        ui.navigation.setOnItemSelectedListener(item -> {
            String target = targets[item.getItemId() - 100];
            if (!screen.equals(target)) ui.navigation.post(() -> root(target));
            return true;
        });
    }

    private void render() {
        cameraController.release();
        position.cancelFix();
        gpsRequestedAt=0;
        updateLocationStatus=null;
        validationMarker=null;
        permissionGranted = null;
        if (operationalMap != null) { operationalMap.dispose(); operationalMap = null; }
        if (!allowed(screen)) { screen = role.isEmpty() ? "A05" : home(); stack.clear(); }
        live.clear();
        body = (LinearLayout) getSupportFragmentManager().findFragmentById(R.id.content).requireView();
        body.removeAllViews();
        ui.header.removeAllViews();
        ui.scroll.scrollTo(0, 0);
        navigation();
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        if (!stack.isEmpty()) {
            TextView back = text("‹", 26, 0xffffffff, true);
            back.setGravity(android.view.Gravity.CENTER);
            back.setContentDescription("Kembali");
            back.setOnClickListener(v -> back());
            bar.addView(back, dp(48), dp(48));
        } else {
            android.widget.ImageView logo = new android.widget.ImageView(this);
            logo.setImageResource(R.drawable.ic_gatel);
            logo.setContentDescription("GATEL");
            bar.addView(logo, dp(42), dp(42));
        }
        TextView title = text(screen.matches("B0[1-3]") ? "Beranda" : titles.get(screen), 20, 0xffffffff, true);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        append(ui.header, bar, -2, 0);
        sensorReadings.clear();
        sensorSummary=null; captureGuidance=null; chartFeed=null;
        subscriptions();

        switch (screen) {
            case "A01": heading("GATEL"); line("Your Location, Your Attendance."); append(body, new android.widget.ProgressBar(this), dp(48), 0); break;
            case "A02": case "A03": case "A04": onboarding(); break;
            case "A05": login(); break;
            case "A06": register(); break;
            case "A07":
                card("Lokasi", "Memeriksa radius presensi dan merekam perjalanan saat pelacakan aktif.");
                card("Kamera", "Foto diambil saat Anda menekan tombol, dianalisis di perangkat, dan disimpan privat.");
                card("Sensor perangkat", "Sensor bawaan dapat dibaca sesuai ketersediaan perangkat. Demo memakai nilai simulasi.");
                action("Kembali ke beranda", true, () -> root(home())); break;
            case "B01": case "B02": case "B03": dashboard(); break;
            case "B04": card("Belum ada notifikasi","Pembaruan presensi dan perjalanan akan muncul di sini."); break;
            case "C01": selectLocation(); break;
            case "C02": validateLocation(); break;
            case "C03":
                heading("Kesiapan perangkat");
                line("Periksa kondisi perangkat sebelum melanjutkan.");
                readinessCards();
                line(getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_ANY)
                        ?"Kamera diperlukan untuk menyimpan foto presensi privat."
                        :"Kamera perangkat tidak terdeteksi.");
                line("Pegang ponsel dengan stabil dan cari cahaya yang cukup. Sensor opsional memberi panduan perangkat.");
                action("Kembali ke validasi lokasi",true,this::back); break;
            case "C04": camera(); break;
            case "C05": preview(); break;
            case "C06": case "C08": success(); break;
            case "C07":
                Attendance open=active();
                if (open==null) {line("Tidak ada sesi aktif."); break;}
                card("Akhiri sesi presensi?", "Lokasi dan foto akan diperiksa kembali sebelum presensi diselesaikan.");
                action("Lanjut ke presensi keluar",true,() -> {
                    if (active()==null || active().id()!=open.id()) return;
                    resetAttempt(true,open.locationId(),open.id());
                    go("C02");
                });
                action("Batal",false,this::back);
                break;
            case "D01": case "D02": case "D03": case "D04": maps(); break;
            case "E01": activityHub(); break;
            case "E02": case "E04": activityForm(); break;
            case "E03": detail("activity", "E04", "E05"); break;
            case "E05":
                deleteScreen("activity", "E01", "Aktivitas dan keterangannya akan dihapus."); break;
            case "F01": line("Periksa sensor perangkat yang digunakan GATEL."); sensorDashboard(); break;
            case "F02": case "F03": case "F04": case "F05": sensorDetail(); break;
            case "F06":
                if (unavailableType==null) line("Pilih sensor di pemantauan untuk melihat status perangkat.");
                else card(SENSORS[unavailableType.ordinal()],sensorStateLabel(sensors.state(unavailableType)));
                link("Kembali ke sensor","F01"); break;
            case "G01": history(false); break;
            case "I05": history(true); break;
            case "G02": case "I06": attendanceDetail(); break;
            case "G03":
                statistics("Kehadiran bulan ini", "yyyy-MM");
                statistics("Kehadiran mingguan", "YYYY-ww");
                link("Ekspor laporan", "G04"); break;
            case "G04": exportScreen(); break;
            case "G05": graphic("grafik"); heading("Presensi akan muncul di sini"); line("Mulai dan akhiri presensi untuk mencatat kehadiran.");
                action("Kembali ke beranda", true, () -> root(home())); break;
            case "H01": profile(); break;
            case "H02": editProfile(); break;
            case "H03": settings(); break;
            case "H04":
                card("Perekaman lokasi", "Rute dicatat sesuai mode GPS selama pelacakan aktif. Pilih Hentikan pada layar Peta untuk mengakhirinya.");
                card("Izin kamera", "Kamera diperlukan untuk mengambil bukti presensi saat Anda menekan Ambil selfie.");
                card("Bukti foto","Foto disimpan privat dan dapat dilihat pemilik serta admin lokal. Deteksi lokal menghitung wajah tanpa menyimpan identitas atau embedding.");
                card("Batas verifikasi","Deteksi wajah tidak memastikan identitas atau liveness.");
                card("Status izin", "Lokasi dan kamera tidak diperlukan untuk menjalankan simulasi."); break;
            case "H05": heading("GATEL"); line("GeoAttend & Location Logger · " + BuildConfig.VERSION_NAME);
                line("Presensi lapangan, pelacakan rute, dan dokumentasi kegiatan.");
                line("Aplikasi Android · Proyek Akhir Pemrograman Mobile · Institut Teknologi Sepuluh Nopember"); break;
            case "H06":
                line("Keluar dari akun demonstrasi di perangkat ini?");
                dangerAction("Keluar", () -> {
                    position.stop();
                    sensors.clear(); frozenReadings.clear(); frozenCharts.clear(); capturedSensors=Collections.emptyList();
                    boolean pause = active() != null && active().tracking().equals("running");
                    int interval = intervalSeconds();
                    runData(() -> {
                        if (pause) repository.tracking("paused", interval);
                        store.logout();
                    }, () -> { pendingCsv = null; resetAttempt(false, -1, -1); root("A05"); });
                }); break;
            case "I01": admin(); break;
            case "I02": records("locations", "I04", "Tambah lokasi", "I03"); break;
            case "I03": case "I04": locationForm(); break;
            default: throw new IllegalStateException("Unknown route " + screen);
        }
    }

    private void onboarding() {
        if (screen.equals("A02")) {
            heading("GATEL");
            line("Catat kehadiran, perjalanan, dan pekerjaan lapangan dalam satu aplikasi.");
            action("Lanjut ke halaman masuk",true,this::finishIntro);
            link("Cara kerja presensi","A03");
            return;
        }
        line(screen.equals("A03")?"GATEL memeriksa lokasi dan mengambil foto dengan izin Anda."
                :"Catat perjalanan dan pekerjaan saat sesi presensi aktif.");
        action("Lanjut ke halaman masuk",true,this::finishIntro);
        if (screen.equals("A03")) link("Tentang perjalanan","A04");
    }

    private void finishIntro() { store.write("intro", "yes"); root("A05"); }

    private void login() {
        if (initialAdminAvailable && role.isEmpty()) {
            initialAdminSetup();
            return;
        }
        LinearLayout page = body;
        body = panel(color(R.color.surface));
        heading("Selamat datang");
        line("Masuk untuk mencatat kehadiran dan aktivitas lapangan.");
        EditText id = input("NRP / ID pengguna", store.read("remember_id", ""));
        EditText password = input("Kata sandi", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        CheckBox remember = new CheckBox(this);
        remember.setText("Ingat saya");
        remember.setChecked(!value(id).isEmpty());
        append(body, remember, dp(48), 8);
        action("Masuk", true, () -> {
            String identifier = value(id), secret = password.getText().toString();
            if (!required(id) || secret.isEmpty()) { if (secret.isEmpty()) password.setError("Kata sandi wajib diisi"); return; }
            boolean saveSession = remember.isChecked();
            runData(() -> auth.login(identifier, secret, saveSession),
                    () -> root(home()));
        });
        link("Daftar akun", "A06");
        body = page;
    }

    private void initialAdminSetup() {
        LinearLayout page = body;
        body = panel(color(R.color.surface));
        heading("Siapkan pengelola perangkat");
        line("Lanjutkan hanya jika Anda bertanggung jawab atas penyiapan awal perangkat GATEL ini.");
        EditText name=input("Nama pengelola",""), id=input("ID pengelola unik",""), email=input("Email","");
        int secretType=InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        EditText password=input("Kata sandi","",secretType), confirmation=input("Ulangi kata sandi","",secretType);
        password.setSaveEnabled(false);
        confirmation.setSaveEnabled(false);
        line("Gunakan minimal 12 karakter, termasuk huruf dan angka.");
        CheckBox authorized=new CheckBox(this);
        authorized.setText(R.string.initial_admin_authorization);
        append(body,authorized,-2,12);
        action("Buat akun pengelola",true,() -> {
            if (!authorized.isChecked()) { message("Konfirmasi kewenangan penyiapan perangkat."); return; }
            String identifier=value(id), display=value(name), mail=value(email);
            String secret=password.getText().toString(), repeated=confirmation.getText().toString();
            runData(() -> {
                var db=DatabaseHelper.get(this).getWritableDatabase();
                com.gatel.app.services.InitialAdminSetup.provision(db,identifier,display,mail,secret,repeated);
                initialAdminAvailable=false;
            },() -> { render(); message("Akun pengelola dibuat. Silakan masuk."); });
        });
        body = page;
    }

    private void register() {
        LinearLayout page = body;
        body = panel(color(R.color.surface));
        heading("Buat akun");
        line("Lengkapi informasi untuk mulai menggunakan GATEL.");
        EditText name = input("Nama lengkap", ""), id = input("NRP / ID pengguna", "");
        EditText email = input("Email", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        int passwordType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        EditText password = input("Kata sandi", "", passwordType);
        EditText confirmation = input("Konfirmasi kata sandi", "", passwordType);
        CheckBox agree = new CheckBox(this);
        agree.setText("Saya setuju menyimpan informasi akun di perangkat ini");
        append(body, agree, -2, 12);
        action("Daftar", true, () -> {
            String secret = password.getText().toString();
            if (!secret.equals(confirmation.getText().toString())) { confirmation.setError("Kata sandi berbeda"); return; }
            if (!agree.isChecked()) { message("Centang persetujuan untuk melanjutkan"); return; }
            String identifier = value(id), display = value(name), mail = value(email);
            runData(() -> auth.register(identifier, display, mail, secret), () -> {
                root("A05"); message("Akun berhasil dibuat");
            });
        });
        body = page;
        action("Kembali ke halaman masuk", false, this::back);
    }

    private void dashboard() {
        long now = System.currentTimeMillis();
        Attendance open=active(), last=completedToday();
        append(body, text("Halo, " + snapshot.user().name, 26, color(R.color.ink), true), -2, 2);
        append(body, text(date(now, "EEEE, d MMMM yyyy"), 14, color(R.color.muted), false), -2, 18);

        long attendanceCount = snapshot.attendances().stream()
                .filter(item -> sameAttendanceDay(item.start(), now)).count();
        long activityCount = snapshot.activities().stream()
                .filter(item -> sameAttendanceDay(item.created(), now)).count();

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(20), dp(20), dp(20), dp(18));
        GradientDrawable heroBackground = new GradientDrawable();
        heroBackground.setColor(color(R.color.brand));
        heroBackground.setCornerRadius(dp(24));
        hero.setBackground(heroBackground);
        hero.setElevation(dp(2));
        append(body, hero, -2, 16);

        if (open!=null) {
            append(hero, text("PRESENSI BERJALAN", 12, color(R.color.accent), true), -2, 8);
            append(hero, text("Sedang bertugas", 23, 0xffffffff, true), -2, 4);
            append(hero, text(open.location(), 16, 0xffffffff, false), -2, 8);
            TextView elapsed=text(sessionText(),15,0xffffffff,false);
            elapsed.setTag("session"); live.add(elapsed); append(hero,elapsed,-2,4);
            append(hero,text(trackingLabel(open)+" · "+activitiesFor(open.id()).size()+" aktivitas",
                    13,color(R.color.accent),false),-2,14);
            dashboardPrimaryAction(hero, "Kelola aktivitas", () -> root("E01"));
        } else if (last!=null) {
            append(hero, text("PRESENSI HARI INI", 12, color(R.color.accent), true), -2, 8);
            append(hero, text("Presensi selesai", 23, 0xffffffff, true), -2, 4);
            append(hero, text(last.location(), 16, 0xffffffff, false), -2, 8);
            append(hero, text(date(last.start(),"HH.mm")+"–"+date(last.end(),"HH.mm")
                    +" · "+duration(last.duration()), 14, color(R.color.accent), false), -2, 14);
            dashboardPrimaryAction(hero, "Lihat riwayat", () -> root("G01"));
        } else {
            List<AttendanceLocation> sites=eligibleSites();
            String guide=sites.isEmpty()?"Belum ada lokasi presensi yang disiapkan pengelola."
                    :sites.size()==1?sites.get(0).name():"Pilih lokasi presensi untuk memulai.";
            append(hero, text("HARI INI", 12, color(R.color.accent), true), -2, 8);
            append(hero, text("Siap untuk presensi?", 23, 0xffffffff, true), -2, 4);
            append(hero, text(guide, 15, 0xffffffff, false), -2, 14);
            dashboardPrimaryAction(hero, "Mulai presensi", this::startFlow).setEnabled(!sites.isEmpty());
        }

        LinearLayout summary = new LinearLayout(this);
        summary.setOrientation(LinearLayout.HORIZONTAL);
        append(body, summary, -2, 16);
        dashboardMetric(summary, String.valueOf(attendanceCount), "Presensi hari ini", "G01");
        dashboardMetric(summary, String.valueOf(activityCount), "Aktivitas hari ini", "E01");
        if (open != null) {
            action("Akhiri presensi",false,() -> root("C07"));
            showStoredProvenance(open,"CHECK_IN");
        } else if (last != null) {
            action("Mulai presensi lagi",false,this::startFlow);
            showStoredProvenance(last,"CHECK_OUT");
        }
    }

    private MaterialButton dashboardPrimaryAction(LinearLayout parent, String label, Runnable click) {
        MaterialButton button = actionIn(parent, label, true, click);
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color(R.color.accent)));
        button.setTextColor(color(R.color.brand));
        button.setCornerRadius(dp(14));
        return button;
    }

    private void dashboardMetric(LinearLayout parent, String value, String label, String target) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(android.view.Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable background = new GradientDrawable();
        background.setColor(color(R.color.surface));
        background.setCornerRadius(dp(18));
        background.setStroke(dp(1), color(R.color.line));
        tile.setBackground(background);
        tile.setClickable(true);
        tile.setFocusable(true);
        tile.setContentDescription(value + " " + label);
        tile.setOnClickListener(v -> root(target));
        android.widget.LinearLayout.LayoutParams params =
                new android.widget.LinearLayout.LayoutParams(0, dp(88), 1);
        params.setMarginEnd(dp(8));
        parent.addView(tile, params);
        append(tile, text(value, 24, color(R.color.brand), true), -2, 2);
        append(tile, text(label, 12, color(R.color.muted), false), -2, 0);
    }

    private Attendance completedToday() {
        long now=System.currentTimeMillis();
        return snapshot.attendances().stream()
                .filter(item -> "COMPLETED".equals(item.status()) && sameAttendanceDay(item.end(),now))
                .max(java.util.Comparator.comparingLong(Attendance::end)).orElse(null);
    }

    private boolean sameAttendanceDay(long first,long second) {
        return com.gatel.app.ui.AttendancePresentation.sameDay(first,second);
    }

    private String trackingLabel(Attendance item) {
        return switch (item.tracking()) {
            case "running" -> "Perjalanan sedang direkam";
            case "paused" -> "Perjalanan dijeda";
            default -> "Pelacakan berhenti";
        };
    }

    private void statistics(String title, String period) {
        long now = System.currentTimeMillis();
        String current = date(now, period);
        int count = 0, completed = 0, late = 0, onTime = 0;
        long duration = 0;
        for (Attendance item : snapshot.attendances()) {
            if (!date(item.start(), period).equals(current)) continue;
            count++;
            if (item.status().equals("COMPLETED")) completed++;
            if (item.punctuality().equals("LATE")) late++;
            if (item.punctuality().equals("ON_TIME")) onTime++;
            duration += item.duration();
        }
        card(title, count == 0 ? "Belum ada presensi pada periode ini" : count + " presensi · " + completed
                + " selesai · " + onTime + " tepat waktu · " + late + " terlambat\nTotal durasi " + duration(duration));
    }

    private List<AttendanceLocation> eligibleSites() {
        return com.gatel.app.ui.AttendancePresentation.eligibleSites(snapshot.locations(),demoMode());
    }

    private void startFlow() {
        List<AttendanceLocation> sites=eligibleSites();
        if (sites.isEmpty()) { message("Belum ada lokasi presensi yang disiapkan pengelola."); return; }
        if (sites.size()==1) {
            resetAttempt(false,sites.get(0).id(),-1);
            go("C02");
        } else {
            resetAttempt(false,-1,-1);
            go("C01");
        }
    }

    private void resetAttempt(boolean checkout, long siteId, long expected) {
        this.checkout = checkout;
        locationId = siteId;
        expectedAttendance = expected;
        gps = face = 0;
        discardSelfie();
        attemptFix = null;
        lastFix = null;
        locationMessage = "";
        locationVisit.reset();
        attemptId = java.util.UUID.randomUUID().toString();
        attemptStarted = System.currentTimeMillis();
        sensors.clear(); capturedSensors=Collections.emptyList(); shakeHandled=0;
    }

    private int attemptRadius() {
        Attendance open = active();
        if (checkout && open != null) return open.radius();
        AttendanceLocation site = site(locationId);
        return site == null ? 0 : site.radius();
    }
    private void selectLocation() {
        heading("Pilih lokasi");
        line("Pilih lokasi presensi yang sudah dikonfirmasi pengelola.");
        EditText search = input("Cari lokasi ITS", "");
        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        append(body, results, -2, 0);
        Runnable refresh = () -> {
            results.removeAllViews();
            for (AttendanceLocation item : eligibleSites()) {
                if (!matches(item.name(), value(search))) continue;
                MaterialButton button = new MaterialButton(this);
                button.setText(item.name() + "\n" + item.address() + " · " + item.arrival() + "–" + item.departure());
                surfaceButton(button);
                button.setOnClickListener(v -> { resetAttempt(false, item.id(), -1); go("C02"); });
                append(results, button, -2, 6);
            }
            if (results.getChildCount() == 0) append(results, text(demoMode() ? "Lokasi tidak ditemukan" : "Belum ada lokasi yang dikonfirmasi admin", 15, color(R.color.muted), false), -2, 0);
        };
        watch(search, refresh);
        refresh.run();
    }

    private static boolean matches(String text, String query) {
        return text.toLowerCase(INDONESIA).contains(query.toLowerCase(INDONESIA));
    }

    private void validateLocation() {
        Attendance open=active();
        AttendanceLocation site=site(locationId);
        if ((!checkout && site==null) || (checkout && open==null)) {line("Pilih lokasi presensi kembali.");return;}
        if (!BuildConfig.DEBUG && checkout && "DEMO".equals(open.source())) {
            line("Sesi lama memakai GPS simulasi. Selesaikan sesi tersebut di build demonstrasi.");return;
        }
        String name=checkout?open.location():site.name();
        GeoPoint coordinate=new GeoPoint(checkout?open.latitude():site.latitude(),checkout?open.longitude():site.longitude());
        int radius=attemptRadius();
        boolean demo=attemptDemo(), confirmed=checkout || site.confirmed();
        heading(name);
        TextView status=text("",19,color(R.color.ink),true);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        TextView distance=text("",15,color(R.color.ink),false);
        LinearLayout summary=panel(color(R.color.surface));
        append(summary,status,-2,6);
        append(summary,distance,-2,4);
        line("Peta lokasi presensi");
        GatelMap map=osm(coordinate);
        map.geofence(coordinate,radius);
        map.marker(coordinate,name);
        if (lastFix!=null) validationMarker=map.marker(new GeoPoint(lastFix.latitude(),lastFix.longitude()),"Lokasi perangkat");
        MaterialButton next=action("Lanjutkan ke selfie",true,() -> {
            if (!demo && !GeofenceValidator.evaluate(lastFix,coordinate.getLatitude(),coordinate.getLongitude(),
                    radius,confirmed,android.os.SystemClock.elapsedRealtimeNanos()).accepted()) {
                refreshGps(false); return;
            }
            attemptFix=demo?null:lastFix;
            attemptStarted=System.currentTimeMillis();
            attemptId=java.util.UUID.randomUUID().toString();
            // Returning from an optional readiness screen or camera must not request GPS again.
            locationVisit.begin(attemptId);
            face=0;
            discardSelfie();
            sensors.clear(); shakeHandled=0;
            go("C04");
        });
        if (demo) action("Atur simulasi GPS",false,() -> choose("Kondisi GPS",GPS,i -> {gps=i;render();}));
        else action("Perbarui lokasi",false,() -> refreshGps(false));
        if (!checkout && eligibleSites().size()>1) action("Ganti lokasi",false,() -> {
            if (!stack.isEmpty() && "C01".equals(stack.get(stack.size()-1))) back();
            else go("C01");
        });
        if (!checkout) link("Periksa kesiapan perangkat","C03");
        LinearLayout details=disclosure("Detail lokasi");
        TextView technical=text("",14,color(R.color.muted),false);
        append(details,technical,-2,4);
        updateLocationStatus=() -> {
            if (demo) {
                DemoVerification.LocationResult result=DemoVerification.LOCATION.read(radius,gps);
                status.setText(GPS[gps]); distance.setText(getString(R.string.location_demo_distance,Math.round(result.distance())));
                technical.setText(getString(R.string.location_radius_accuracy,radius,Math.round(result.accuracy())));
                next.setEnabled(result.passes(radius)); return;
            }
            GeofenceValidator.Result result=GeofenceValidator.evaluate(lastFix,coordinate.getLatitude(),coordinate.getLongitude(),
                    radius,confirmed,android.os.SystemClock.elapsedRealtimeNanos());
            String label=!locationMessage.isEmpty()?locationMessage:!fineLocation()?"Aktifkan izin lokasi presisi."
                    :geofenceLabel(result.status());
            status.setText(label);
            distance.setText(lastFix!=null && Double.isFinite(result.meters())
                    ?getString(R.string.location_distance,Math.round(result.meters())):"");
            technical.setText("Radius "+radius+" m"+(lastFix==null?"":" · Akurasi ±"+Math.round(lastFix.accuracy())
                    +" m · "+date(lastFix.time(),"HH.mm.ss")));
            next.setEnabled(locationMessage.isEmpty() && fineLocation() && result.accepted());
        };
        updateLocationStatus.run();
        scheduleAutomaticFix();
    }

    private void scheduleAutomaticFix() {
        if (!sensorForeground || !"C02".equals(screen) || attemptDemo() || updateLocationStatus==null) return;
        String attempt=attemptId;
        ui.getRoot().post(() -> {
            if (sensorForeground && "C02".equals(screen) && java.util.Objects.equals(attempt,attemptId)
                    && locationVisit.begin(attempt)) refreshGps(false);
        });
    }

    private boolean demoMode() { return BuildConfig.DEBUG && store.read("gps_mode","REAL").equals("DEMO"); }
    private boolean attemptDemo() {
        Attendance open = active();
        return checkout && open != null ? open.source().equals("DEMO") : demoMode();
    }

    private GatelMap osm(GeoPoint center) { return osm(body,center); }

    private GatelMap osm(LinearLayout parent,GeoPoint center) {
        operationalMap = new GatelMap(this,center);
        append(parent,operationalMap,dp(280),12);
        return operationalMap;
    }

    private static String geofenceLabel(GeofenceValidator.Status status) {
        switch (status) {
            case INSIDE: return "Anda berada dalam area presensi.";
            case OUTSIDE: return "Anda berada di luar area presensi.";
            case UNCERTAIN_BOUNDARY: return "Posisi dekat batas, ambil lokasi lagi";
            case LOW_ACCURACY: return "Lokasi belum cukup akurat.";
            case STALE: return "Lokasi sudah kedaluwarsa";
            case SITE_UNVERIFIED: return "Koordinat belum dikonfirmasi admin";
            case MOCK_LOCATION: return "Fake GPS detected";
            default: return "Lokasi belum tersedia";
        }
    }

    private boolean fineLocation() {
        return androidx.core.content.ContextCompat.checkSelfPermission(this,android.Manifest.permission.ACCESS_FINE_LOCATION)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private void appLocationSettings() {
        startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.fromParts("package",getPackageName(),null)));
    }

    private void requestFix(java.util.function.Consumer<LocationFix> callback, Runnable failure) {
        String route = screen;
        long user = snapshot.user() == null ? 0 : snapshot.user().id;
        Runnable read = () -> {
            if (!visible || !route.equals(screen) || snapshot.user() == null || user != snapshot.user().id) return;
            if (com.google.android.gms.common.GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(this) != 0) {
                message("Google Play Services tidak tersedia."); failure.run(); return;
            }
            android.location.LocationManager manager = (android.location.LocationManager)getSystemService(LOCATION_SERVICE);
            if (!androidx.core.location.LocationManagerCompat.isLocationEnabled(manager)) {
                message("Aktifkan lokasi perangkat."); failure.run();
                startActivity(new Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)); return;
            }
            message(getString(R.string.location_searching));
            position.current(fix -> { if (visible && route.equals(screen)) callback.accept(fix); },
                    () -> { if (visible && route.equals(screen)) failure.run(); });
        };
        if (fineLocation()) read.run();
        else if (!store.read("gps_permission_requested","").isEmpty() &&
                !shouldShowRequestPermissionRationale(android.Manifest.permission.ACCESS_FINE_LOCATION)) {
            message("Aktifkan izin lokasi presisi di pengaturan aplikasi.");
            appLocationSettings();
            failure.run();
        } else {
            permissionGranted=read;
            store.write("gps_permission_requested","yes");
            locationPermission.launch(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION,android.Manifest.permission.ACCESS_COARSE_LOCATION});
        }
    }

    private boolean selfieDemo() {
        return BuildConfig.DEBUG && "DEMO".equals(store.read("selfie_mode","REAL"));
    }

    private boolean cameraGranted() {
        return androidx.core.content.ContextCompat.checkSelfPermission(this,android.Manifest.permission.CAMERA)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private void discardSelfie() {
        FaceEvidence evidence=verifiedFace;
        verifiedFace=null;
        capturedSensors=Collections.emptyList();
        if (evidence!=null && evidence.captureId!=null) AttendancePhotoStore.IO.execute(() -> photos.abandon(evidence.captureId));
    }

    private void camera() {
        if (attemptId==null || snapshot.user()==null) { line("Mulai kembali verifikasi lokasi."); return; }
        if (selfieDemo()) {
            FieldGraphic view=graphic("face");
            card(FACE[face],"Kamera dan deteksi wajah simulasi");
            compactReadiness();
            action("Ganti kamera",false,view::toggleAppearance);
            action("Atur simulasi selfie",false,() -> choose("Kondisi kamera",FACE,i -> {face=i;render();}));
            action("Ambil selfie",true,() -> {
                verifiedFace=FaceEvidence.demo(snapshot.user().id,locationId,expectedAttendance,attemptId,DemoVerification.FACE.read(face));
                capturedSensors=sensors.capture(attemptStarted);
                go("C05");
            });
            action("Batal",false,this::back);
            return;
        }
        if (!cameraGranted()) {
            line("Izin kamera diperlukan untuk mengambil bukti presensi.");
            action("Izinkan kamera",true,() -> {
                if ("yes".equals(store.read("camera_requested","no"))
                        && !shouldShowRequestPermissionRationale(android.Manifest.permission.CAMERA)) appLocationSettings();
                else {
                    store.write("camera_requested","yes");
                    cameraPermission.launch(android.Manifest.permission.CAMERA);
                }
            });
            action("Pengaturan aplikasi",false,this::appLocationSettings);
            action("Batal",false,this::back);
            return;
        }
        android.widget.FrameLayout surface=new android.widget.FrameLayout(this);
        PreviewView livePreview=new PreviewView(this);
        livePreview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        surface.addView(livePreview,new android.widget.FrameLayout.LayoutParams(-1,-1));
        View guide=new View(this) {
            private final android.graphics.Paint ink=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.RectF bounds=new android.graphics.RectF();
            @Override protected void onDraw(android.graphics.Canvas canvas) {
                ink.setStyle(android.graphics.Paint.Style.STROKE);
                ink.setStrokeWidth(dp(2)); ink.setColor(0xff35d4ba);
                bounds.set(getWidth()*.23f,getHeight()*.15f,getWidth()*.77f,getHeight()*.85f);
                canvas.drawOval(bounds,ink);
            }
        };
        guide.setContentDescription("Panduan posisi wajah");
        surface.addView(guide,new android.widget.FrameLayout.LayoutParams(-1,-1));
        append(body,surface,dp(272),10);
        TextView status=text("Menyiapkan kamera…",14,color(R.color.ink),true);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        append(body,status,-2,6);
        line("Posisikan wajah pada panduan. Foto diambil hanya saat tombol ditekan.");
        compactReadiness();
        MaterialButton[] controls=new MaterialButton[3];
        java.util.function.Consumer<String> feedback=value -> {
            status.setText(value);
            boolean ready=cameraController.state()==CameraController.State.READY;
            controls[0].setEnabled(ready && cameraController.canSwitch());
            controls[1].setEnabled(ready);
            controls[2].setVisibility(cameraController.state()==CameraController.State.ERROR?View.VISIBLE:View.GONE);
        };
        controls[0]=action("Ganti kamera",false,() -> cameraController.bind(livePreview,true,feedback));
        controls[1]=action("Ambil selfie",true,() -> {
            if (!cameraGranted()) {render();return;}
            discardSelfie();
            CameraController.Owner owner=new CameraController.Owner(snapshot.user().id,locationId,expectedAttendance,attemptId);
            cameraController.take(owner,() -> capturedSensors=sensors.capture(attemptStarted), evidence -> {
                if (!screen.equals("C04") || !owner.attempt().equals(attemptId)
                        || snapshot.user()==null || snapshot.user().id!=owner.user()) {
                    AttendancePhotoStore.IO.execute(() -> photos.abandon(evidence.captureId)); return;
                }
                verifiedFace=evidence;
                go("C05");
            },feedback);
        });
        controls[2]=action("Coba kamera lagi",false,() -> cameraController.bind(livePreview,false,feedback));
        controls[0].setEnabled(false); controls[1].setEnabled(false); controls[2].setVisibility(View.GONE);
        action("Batal",false,this::back);
        if (sensorForeground) cameraController.bind(livePreview,false,feedback);
    }

    private void preview() {
        FaceEvidence evidence=verifiedFace;
        if (evidence==null) { line("Bukti foto tidak tersedia."); action("Ambil foto ulang",true,this::back); return; }
        MaterialButton[] confirmPhoto=new MaterialButton[1];
        if ("DEMO".equals(evidence.cameraSource)) {
            graphic("face");
            line("Kamera dan deteksi wajah masih simulasi.");
        } else {
            android.widget.ImageView image=new android.widget.ImageView(this);
            image.setContentDescription("Pratinjau foto presensi");
            image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            append(body,image,dp(272),8);
            AttendancePhotoStore.IO.execute(() -> {
                android.graphics.Bitmap decoded=null;
                try {
                    java.io.File file=photos.staged(evidence.captureId);
                    if (AttendancePhotoStore.digest(file).equals(evidence.sha256))
                        decoded=AttendancePhotoStore.decode(file,720);
                } catch (java.io.IOException ignored) { }
                android.graphics.Bitmap bitmap=decoded;
                runOnUiThread(() -> {
                    if (isDestroyed() || verifiedFace!=evidence || !image.isAttachedToWindow()) {
                        if (bitmap!=null) bitmap.recycle();
                        return;
                    }
                    if (bitmap==null) {message("Foto tidak dapat dibaca. Ambil ulang foto.");return;}
                    image.setImageBitmap(bitmap);
                    confirmPhoto[0].setEnabled(stillEligible(evidence));
                });
            });
        }
        String verdict=evidence.count==1?"Satu wajah terdeteksi. Foto siap digunakan sebagai bukti presensi.":evidence.count==0
                ?"Tidak ada wajah terdeteksi. Ambil ulang foto.":evidence.count>1
                ?"Lebih dari satu wajah terdeteksi. Ambil ulang foto.":"Deteksi wajah gagal. Coba kembali.";
        line(verdict);
        LinearLayout reviewDetails=disclosure("Detail verifikasi");
        append(reviewDetails,text((evidence.count>=0?"Jumlah wajah "+evidence.count+" · ":"")
                +date(evidence.capturedAt,"HH.mm.ss")+" · GPS "+(attemptDemo()?"simulasi":"perangkat")
                +" · Snapshot sensor "+capturedSensors.stream().filter(SensorSnapshot::usable).count()+"/4",14,color(R.color.ink),false),-2,4);
        action("Ambil foto ulang",false,this::back);
        confirmPhoto[0]=action("Konfirmasi presensi",true,() -> {
            if (!stillEligible(evidence)) {message("Bukti foto kedaluwarsa. Ambil ulang foto.");return;}
            if (!attemptDemo() && GeofenceValidator.quality(attemptFix,android.os.SystemClock.elapsedRealtimeNanos())
                    != GeofenceValidator.Status.INSIDE) {
                requestFix(fix -> { if (verifiedFace==evidence && stillEligible(evidence)) {attemptFix=fix;saveAttendance();} },
                        () -> message("Lokasi belum tersedia."));
            } else saveAttendance();
        });
        confirmPhoto[0].setEnabled("DEMO".equals(evidence.cameraSource) && stillEligible(evidence));
    }

    private boolean stillEligible(FaceEvidence evidence) {
        return snapshot.user()!=null && FaceValidationPolicy.eligible(evidence,snapshot.user().id,locationId,
                expectedAttendance,attemptId,attemptStarted,System.currentTimeMillis(),
                android.os.SystemClock.elapsedRealtimeNanos(),BuildConfig.DEBUG,!attemptDemo());
    }

    private void saveAttendance() {
        if (!attemptDemo() && (!fineLocation() || attemptFix == null)) { message("Lokasi presisi wajib diaktifkan."); return; }
        boolean finishing=checkout;
        VerificationAttempt verification = new VerificationAttempt(snapshot.user().id,locationId,expectedAttendance,
                attemptId,attemptStarted,attemptFix,gps,verifiedFace,capturedSensors);
        long[] saved=new long[1];
        runData(() -> saved[0]=repository.confirm(verification),() -> {
            if (finishing) position.stop();
            selected=saved[0]; resetAttempt(false,-1,-1); root(finishing?"C08":"C06");
        });
    }

    private void success() {
        Attendance item=attendance(selected);
        if (item==null) {line("Presensi tidak tersedia.");return;}
        boolean completed="C08".equals(screen);
        LinearLayout confirmation=new LinearLayout(this);
        confirmation.setOrientation(LinearLayout.VERTICAL);
        confirmation.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        confirmation.setPadding(dp(22),dp(24),dp(22),dp(22));
        GradientDrawable confirmationBackground=new GradientDrawable();
        confirmationBackground.setColor(color(R.color.brand));
        confirmationBackground.setCornerRadius(dp(24));
        confirmation.setBackground(confirmationBackground);
        append(body,confirmation,-2,18);
        TextView mark=text("✓",34,color(R.color.brand),true);
        mark.setGravity(android.view.Gravity.CENTER);
        GradientDrawable markBackground=new GradientDrawable();
        markBackground.setShape(GradientDrawable.OVAL);
        markBackground.setColor(color(R.color.accent));
        mark.setBackground(markBackground);
        LinearLayout.LayoutParams markParams=new LinearLayout.LayoutParams(dp(64),dp(64));
        markParams.bottomMargin=dp(12);
        confirmation.addView(mark,markParams);
        append(confirmation,text(completed?"Presensi selesai":"Presensi dimulai",
                24,android.graphics.Color.WHITE,true),-2,6);
        append(confirmation,text(item.location(),16,android.graphics.Color.WHITE,false),-2,4);
        append(confirmation,text(date(completed?item.end():item.start(),"HH.mm")+" WIB",
                14,color(R.color.accent),false),-2,0);
        if (completed) {
            line(duration(item.duration())+" · "+activitiesFor(item.id()).size()+" aktivitas");
            action("Lihat riwayat",true,() -> root("G01"));
            action("Kembali ke beranda",false,() -> root(home()));
        } else {
            action("Kembali ke beranda",true,() -> root(home()));
            action("Mulai pelacakan",false,() -> changeTracking("running","D02"));
        }
        showStoredProvenance(item,completed?"CHECK_OUT":"CHECK_IN");
    }

    private void maps() {
        Attendance open=active();
        Attendance target=screen.equals("D04")?attendance(selected):open;
        if (screen.equals("D01")) heading("Lokasi presensi");
        else if (screen.equals("D04")) heading("Ringkasan perjalanan");
        else heading(screen.equals("D03")?"Perjalanan dijeda":"Pelacakan langsung");
        GeoPoint center=target==null?new GeoPoint(-7.2813,112.7946):new GeoPoint(target.latitude(),target.longitude());
        GatelMap map=osm(center);
        if (screen.equals("D01")) {
            for (AttendanceLocation site : snapshot.locations()) {
                if (!site.confirmed()) continue;
                GeoPoint point=new GeoPoint(site.latitude(),site.longitude());
                map.geofence(point,site.radius()); map.marker(point,site.name()+" · "+site.radius()+" m");
            }
            action("Tampilkan lokasi saya",false,() -> requestFix(fix -> {
                GeoPoint p=new GeoPoint(fix.latitude(),fix.longitude()); map.marker(p,"Lokasi perangkat"); map.center(p);
                message(fix.latitude()+", "+fix.longitude());
            },() -> message("Lokasi perangkat belum tersedia.")));
            if (open!=null) link("Buka pelacakan",tracker());
            Attendance record=open==null?lastCompleted():open;
            if (record!=null) action("Detail perjalanan",false,() -> {selected=record.id();go("D04");});
            return;
        }
        if (target==null) { line("Perjalanan tidak tersedia."); return; }
        drawStoredRoute(map,target,true);
        line(target.trackingSource().equals("REAL") ? "Pelacakan GPS nyata · hanya saat aplikasi terlihat"
                : "Pelacakan simulasi · tanpa sampel koordinat");
        if (screen.equals("D04")) {
            card(target.location(),routeMetrics(target));
            for (FieldActivity item:activitiesFor(target.id())) card(item.title(),item.category());
            return;
        }
        TextView current=text(sessionText(),17,color(R.color.ink),true);
        current.setTag("session"); live.add(current); append(panel(color(R.color.surface)),current,-2,0);
        if (target.tracking().equals("running")) action("Jeda pelacakan",true,() -> changeTracking("paused","D03"));
        else action(target.tracking().equals("paused")?"Lanjutkan pelacakan":"Mulai pelacakan",true,() -> changeTracking("running","D02"));
        action("Hentikan pelacakan",false,() -> confirm("Hentikan pelacakan?","Ringkasan perjalanan akan disimpan.","Hentikan pelacakan",
                () -> {selected=target.id();changeTracking("stopped","D04");}));
        link("Tambah aktivitas","E02");
    }

    private void drawStoredRoute(GatelMap map, Attendance target, boolean fit) {
        if (!target.trackingSource().equals("REAL")) return;
        DATA.execute(() -> {
            try {
                List<LocationPoint> points=repository.route(target.id());
                runOnUiThread(() -> {
                    if (map==operationalMap && visible && !isDestroyed()) map.route(points,!target.active(),fit);
                });
            } catch (RuntimeException ignored) { }
        });
    }

    private int intervalSeconds() {
        String value = store.read("interval", "5 detik");
        return value.equals("30 detik") ? 30 : value.equals("10 detik") ? 10 : 5;
    }

    private void changeTracking(String state, String destination) {
        Attendance open=active();
        if (open==null) { message("Mulai presensi terlebih dahulu."); return; }
        if (state.equals("running") && open.trackingSource().equals("REAL") && !fineLocation()) {
            requestFix(fix -> changeTracking(state,destination),() -> message("Lokasi perangkat belum tersedia."));
            return;
        }
        position.stop();
        int interval=intervalSeconds();
        runData(() -> {
            repository.tracking(state,interval);
            if (state.equals("running") && !visible) repository.tracking("paused",interval);
        },() -> { root(destination); attachTracking(); });
    }

    private void attachTracking() {
        Attendance open=active();
        if (!visible || open==null || !open.tracking().equals("running") || !open.trackingSource().equals("REAL")) return;
        if (!fineLocation()) { changeTracking("paused","D03"); return; }
        position.start(open.interval(), fix -> {
            if (!visible || !fineLocation()) { changeTracking("paused","D03"); return; }
            DATA.execute(() -> {
                try {
                    repository.appendRoute(open.id(),open.segment(),fix);
                    OperationalRepository.Snapshot updated=repository.snapshot();
                    runOnUiThread(() -> {
                        Attendance current=active();
                        if (!visible || busy || current==null || current.id()!=open.id() || current.segment()!=open.segment()
                                || !current.tracking().equals("running")) return;
                        snapshot=updated;
                        if (operationalMap!=null && screen.equals("D02")) drawStoredRoute(operationalMap,active(),false);
                    });
                } catch (RuntimeException ignored) { }
            });
        },() -> {
            message("Pelacakan dijeda karena lokasi perangkat tidak tersedia.");
            changeTracking("paused","D03");
        });
    }

    private String routeMetrics(Attendance item) {
        long live=SQLiteOperations.liveSeconds(item,System.currentTimeMillis());
        boolean real=item.trackingSource().equals("REAL");
        long added=real?0:live/item.interval();
        return duration(item.tracked()+live)+" · "+Math.round(item.distance()+added*7)+" m · "
                +(item.points()+added)+" titik · "+(real?"GPS nyata":"simulasi");
    }

    private List<FieldActivity> activitiesFor(long attendanceId) {
        ArrayList<FieldActivity> results = new ArrayList<>();
        for (FieldActivity item : snapshot.activities()) if (item.attendanceId() == attendanceId) results.add(item);
        return results;
    }

    private boolean canChangeActivity(FieldActivity item) {
        Attendance open = active();
        return open != null && open.id() == item.attendanceId();
    }
    private String sessionText() {
        Attendance open = active();
        if (open == null) return "Belum ada sesi aktif";
        if (screen.startsWith("D")) return (open.tracking().equals("running") ? "Pelacakan aktif"
                : open.tracking().equals("paused") ? "Pelacakan dijeda" : "Pelacakan berhenti") + "\n" + routeMetrics(open);
        return "Presensi masuk " + date(open.start(), "HH.mm") + " · "
                + duration(AttendancePolicy.seconds(open.start(), System.currentTimeMillis()));
    }

    private void watch(EditText field, Runnable changed) {
        field.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { changed.run(); }
            @Override public void afterTextChanged(android.text.Editable s) { }
        });
    }

    private void activityHub() {
        Attendance open=active();
        heading("Perjalanan");
        if (open==null) {
            line("Mulai presensi untuk merekam perjalanan dan menambah aktivitas.");
            action("Mulai presensi",true,this::startFlow);
        } else {
            LinearLayout journey=panel(color(R.color.surface));
            append(journey,text(trackingLabel(open),17,color(R.color.ink),true),-2,4);
            TextView metrics=text(routeMetrics(open),15,color(R.color.muted),false);
            metrics.setTag("journey");
            live.add(metrics);
            append(journey,metrics,-2,0);
            if ("running".equals(open.tracking()))
                action("Jeda perjalanan",false,() -> changeTracking("paused","E01"));
            else action("paused".equals(open.tracking())?"Lanjutkan perjalanan":"Mulai pelacakan",false,
                    () -> changeTracking("running","E01"));
            if (!"stopped".equals(open.tracking()))
                action("Hentikan pelacakan",false,() -> confirm("Hentikan pelacakan?","Titik yang sudah tercatat tetap tersimpan.",
                        "Hentikan pelacakan",() -> changeTracking("stopped","E01")));
        }
        link("Lihat peta perjalanan","D01");
        heading("Catatan pekerjaan");
        if (open!=null) {
            action("Tambah aktivitas",true,() -> {selected=-1; go("E02");});
            List<FieldActivity> current=activitiesFor(open.id());
            if (current.isEmpty()) line("Belum ada aktivitas pada sesi ini.");
            for (FieldActivity item:current) activityRow(body,item);
        }
        LinearLayout older=disclosure("Catatan sebelumnya");
        boolean found=false;
        for (FieldActivity item:snapshot.activities()) {
            if (open!=null && item.attendanceId()==open.id()) continue;
            activityRow(older,item);
            found=true;
        }
        if (!found) append(older,text("Belum ada catatan sebelumnya.",14,color(R.color.muted),false),-2,4);
    }

    private void activityRow(LinearLayout parent,FieldActivity item) {
        listAction(parent,item.id(),item.title()+" · "+item.category()+" · "+date(item.created(),"d MMM · HH.mm"),"E03");
        showActivityDocumentation(parent,item);
    }

    private void showActivityDocumentation(LinearLayout parent,FieldActivity item) {
        if (item.description()!=null && !item.description().isEmpty())
            append(parent,text(item.description(),14,color(R.color.muted),false),-2,6);
        showActivityDocumentationImage(parent,item,false);
    }

    private void showActivityDocumentationImage(LinearLayout parent,FieldActivity item,boolean showFullImage) {
        if (item.photo()==null || item.photo().isEmpty()) return;
        android.widget.ImageView image=new android.widget.ImageView(this);
        try { image.setImageURI(android.net.Uri.parse(item.photo())); }
        catch (SecurityException revoked) {
            append(parent,text("Dokumentasi foto tidak dapat ditampilkan.",14,color(R.color.muted),false),-2,6);
            return;
        }
        if (image.getDrawable()==null) {
            append(parent,text("Dokumentasi foto tidak dapat ditampilkan.",14,color(R.color.muted),false),-2,6);
            return;
        }
        image.setScaleType(showFullImage
                ?android.widget.ImageView.ScaleType.FIT_CENTER
                :android.widget.ImageView.ScaleType.CENTER_CROP);
        image.setContentDescription("Dokumentasi foto aktivitas");
        android.widget.FrameLayout frame=new android.widget.FrameLayout(this);
        frame.addView(image,new android.widget.FrameLayout.LayoutParams(-1,-1));
        String timestamp=item.photoAddedAt()>0
                ?"Foto ditambahkan · "+date(item.photoAddedAt(),"d MMM yyyy · HH.mm")
                :"Waktu penambahan foto tidak tercatat";
        TextView label=text(timestamp,12,android.graphics.Color.WHITE,true);
        label.setContentDescription(timestamp);
        label.setPadding(dp(8),dp(5),dp(8),dp(5));
        android.graphics.drawable.GradientDrawable background=new android.graphics.drawable.GradientDrawable();
        background.setColor(android.graphics.Color.argb(190,0,0,0));
        background.setCornerRadius(dp(8));
        label.setBackground(background);
        android.widget.FrameLayout.LayoutParams labelParams=new android.widget.FrameLayout.LayoutParams(
                -2,-2,android.view.Gravity.BOTTOM|android.view.Gravity.START);
        labelParams.setMargins(dp(8),0,0,dp(8));
        frame.addView(label,labelParams);
        append(parent,frame,dp(144),8);
    }

    private void records(String key, String detail, String addLabel, String add) {
        boolean sites = key.equals("locations");
        heading(sites ? "Lokasi presensi" : "Aktivitas lapangan");
        line(sites ? "Kelola lokasi dan batas presensi perangkat ini." : "Temukan dan kelola catatan aktivitas.");
        action(addLabel, true, () -> { selected = -1; go(add); });
        EditText search = input(sites ? "Cari lokasi" : "Cari aktivitas", "");
        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        append(body, results, -2, 4);
        Runnable refresh = () -> {
            results.removeAllViews();
            if (sites) {
                for (AttendanceLocation item : snapshot.locations())
                    if (matches(item.name()+" "+item.address(),value(search))) listAction(results,item.id(),item.name()
                            + "\n" + item.radius() + " m · " + (item.active() ? "Aktif" : "Nonaktif")
                            + " · " + (item.confirmed()?"Koordinat dikonfirmasi":"Koordinat belum dikonfirmasi"),detail);
            } else {
                for (FieldActivity item : snapshot.activities())
                    if (matches(item.title(), value(search))) listAction(results,item.id(),item.title()+"\n"+item.category(),detail);
            }
            if (results.getChildCount() == 0) append(results,text("Belum ada hasil",15,color(R.color.muted),false),-2,0);
        };
        watch(search,refresh); refresh.run();
    }

    private MaterialButton listAction(LinearLayout parent, long id, String name, String target) {
        MaterialButton button = new MaterialButton(this);
        button.setText(name);
        surfaceButton(button);
        button.setOnClickListener(v -> { selected = id; go(target); });
        append(parent,button,-2,8);
        return button;
    }

    private void surfaceButton(MaterialButton button) {
        button.setAllCaps(false);
        button.setTextColor(color(R.color.ink));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color(R.color.surface)));
        button.setStrokeColor(android.content.res.ColorStateList.valueOf(color(R.color.line)));
        button.setStrokeWidth(dp(1));
        button.setCornerRadius(dp(18));
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setMinHeight(dp(64));
        button.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.START);
        button.setPadding(dp(18), dp(12), dp(18), dp(12));
    }

    private String currentLocation() {
        Attendance item = active();
        return item == null ? "" : item.location();
    }

    private void activityForm() {
        boolean editing = screen.equals("E04");
        FieldActivity item = editing ? activity(selected) : null;
        if (active() == null || editing && (item == null || !canChangeActivity(item))) {
            line("Aktivitas hanya dapat diubah selama sesi presensi aktif."); return;
        }
        heading(editing ? "Edit aktivitas" : "Catat aktivitas");
        line("Tambahkan ringkasan pekerjaan dan dokumentasi pendukung.");
        EditText title = input("Judul aktivitas", item == null ? "" : item.title());
        String[] category = {item == null ? CATEGORIES[0] : item.category()};
        MaterialButton categoryButton = action(category[0], false, () -> choose("Kategori aktivitas", CATEGORIES, i -> {
            category[0] = CATEGORIES[i]; renderCategory(category[0]);
        }));
        categoryButton.setTag("category");
        EditText notes = input("Deskripsi", item == null ? "" : item.description(), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        LinearLayout base=body;
        body=disclosure("Dokumentasi pendukung");
        line(currentLocation());
        LocationFix[] activityFix = new LocationFix[1];
        TextView locationStatus = text("Koordinat kegiatan belum tersedia",14,color(R.color.muted),false);
        append(body,locationStatus,-2,8);
        if (!editing) action("Gunakan lokasi saat ini",false,() -> requestFix(fix -> {
            if (GeofenceValidator.quality(fix,android.os.SystemClock.elapsedRealtimeNanos()) != GeofenceValidator.Status.INSIDE) {
                activityFix[0]=null; locationStatus.setText("Lokasi belum memenuhi akurasi"); return;
            }
            activityFix[0]=fix; locationStatus.setText("GPS nyata · "+fix.latitude()+", "+fix.longitude());
        },() -> locationStatus.setText("Lokasi tidak tersedia. Aktivitas dapat disimpan tanpa koordinat.")));
        else if (item.latitude()!=null) locationStatus.setText("GPS nyata · "+item.latitude()+", "+item.longitude());
        activityImagePicker(selectedActivityImage == null ? (item == null ? "" : item.photo()) : selectedActivityImage);
        body=base;
        action("Simpan aktivitas", true, () -> {
            if (!required(title) || !required(notes)) return;
            String name = value(title), description = value(notes), kind = category[0];
            String photo = selectedActivityImage == null ? (item == null ? "" : item.photo()) : selectedActivityImage;
            long photoAddedAt=selectedActivityPhotoAddedAt>0?selectedActivityPhotoAddedAt
                    :item!=null && photo.equals(item.photo())?item.photoAddedAt():0;
            LocationFix captured = fineLocation() ? activityFix[0] : null;
            runData(() -> repository.saveActivity(item == null ? -1 : item.id(), name, kind, description,
                            photo,photoAddedAt,captured),
                    () -> { root("E01"); message("Aktivitas disimpan"); });
        });
        action("Batal", false, this::back);
    }

    private void renderCategory(String category) {
        MaterialButton button = body.findViewWithTag("category");
        if (button != null) button.setText(category);
    }

    private void detail(String key, String edit, String delete) {
        FieldActivity item = activity(selected);
        if (item == null) { line("Aktivitas tidak tersedia."); return; }
        heading(item.title());
        showActivityDocumentationImage(body,item,true);
        card(item.category(), item.description());
        card("Lokasi dan waktu", item.location() + "\n" + date(item.created(), "d MMM · HH.mm"));
        if (item.latitude()!=null && item.longitude()!=null) {
            GeoPoint point = new GeoPoint(item.latitude(),item.longitude());
            osm(point).marker(point,"Lokasi kegiatan · GPS nyata");
        } else line("Koordinat kegiatan tidak tersedia.");
        if (canChangeActivity(item)) { link("Edit aktivitas", edit); link("Hapus aktivitas", delete); }
        else line("Aktivitas dari sesi selesai hanya dapat dilihat.");
    }

    private void deleteScreen(String key, String target, String description) {
        FieldActivity item = activity(selected);
        if (item == null || !canChangeActivity(item)) { line("Aktivitas tidak tersedia untuk dihapus."); return; }
        line(description);
        action("Hapus", true, () -> confirm("Hapus aktivitas?", description, "Hapus", () ->
                runData(() -> repository.deleteActivity(item.id()), () -> { root(target); message("Aktivitas dihapus"); })));
        action("Batal", false, this::back);
    }

    private String sensorValue(int index) {
        Type type=Type.values()[index];
        if (screen.startsWith("F") && !monitoring && frozenReadings.containsKey(type))
            return frozenReadings.get(type)+"\nPemantauan dijeda";
        SensorSnapshot sample=sensors.latest(type);
        State state=sensors.state(type);
        if (state!=State.AVAILABLE || sample==null)
            return sensorStateLabel(state)+(sample==null?"":" · "+date(sample.recordedAt(),"HH.mm.ss"));
        SensorController.DeviceReadiness readiness=sensors.readiness();
        String guidance;
        switch (type) {
            case LIGHT: guidance=SensorPolicies.lighting(sample.scalar())+(sample.scalar()<30?" · Cari sumber cahaya":""); break;
            case PROXIMITY: guidance=readiness.obstruction()?"Dekat · Kemungkinan tertutup":"Jauh · Tidak tertutup"; break;
            case GYROSCOPE: guidance=readiness.rotationStable()?"Rotasi rendah · Stabil":sample.scalar()>=0.35?"Berputar":"Menilai rotasi"; break;
            default: guidance=readiness.motionStable()?"Stabil":"Bergerak atau menunggu stabil";
        }
        return measurement(sample)+(type==Type.PROXIMITY?"":" · ")+guidance+"\n"+date(sample.recordedAt(),"HH.mm.ss")
                +" · "+(sample.source().equals("REAL")?"API sensor Android":"Simulasi");
    }

    private static String measurement(SensorSnapshot sample) {
        if (!sample.usable()) return sensorStateLabel(sample.state());
        if (sample.type().vector) return String.format(INDONESIA,"X %.2f · Y %.2f · Z %.2f %s\nMagnitudo %.2f %s",
                sample.x(),sample.y(),sample.z(),sample.type().unit,sample.scalar(),sample.type().unit);
        if (sample.type()==Type.PROXIMITY) return "";
        return String.format(INDONESIA,"%.1f %s",sample.scalar(),sample.type().unit);
    }

    private static String sensorStateLabel(State state) {
        switch (state) {
            case UNAVAILABLE: return "Sensor tidak tersedia";
            case REGISTRATION_FAILED: return "Registrasi sensor gagal";
            case PAUSED: return "Pemantauan dijeda";
            case STALE: return "Pembacaan kedaluwarsa";
            case WAITING: return "Menunggu pembacaan";
            default: return "Pembacaan tersedia";
        }
    }

    private void updateSensorViews() {
        if (screen.startsWith("F") && !monitoring) return;
        for (Type type:sensorReadings.keySet()) {
            TextView reading=sensorReadings.get(type);
            String value=sensorValue(type.ordinal());
            if (!value.contentEquals(reading.getText())) reading.setText(value);
        }
        if (captureGuidance!=null) {
            String guidance=captureGuidanceText();
            if (!guidance.contentEquals(captureGuidance.getText())) captureGuidance.setText(guidance);
        }
        if (sensorSummary!=null) {
            String value=screen.equals("F02")?shakeSummary():dashboardSummary();
            if (!value.contentEquals(sensorSummary.getText())) sensorSummary.setText(value);
        }
    }

    private String dashboardSummary() {
        int count=0;
        long last=0;
        for (Type type:Type.values()) {
            if (sensors.capability(type).present()) count++;
            SensorSnapshot sample=sensors.latest(type);
            if (sample!=null) last=Math.max(last,sample.recordedAt());
        }
        return (monitoring?"Pemantauan aktif":"Pemantauan dijeda")+" · "+count+"/4 sensor tersedia\n"
                +(sensorDemo()?"Simulasi":"API sensor Android")+(last>0?" · Pembaruan "+date(last,"HH.mm.ss"):"");
    }

    private String shakeSummary() {
        return "Guncangan sesi ini: "+sensors.shakeCount()+(sensors.lastShakeAt()>0?" · Terakhir "+date(sensors.lastShakeAt(),"HH.mm.ss"):"");
    }

    private boolean sensorDemo() { return BuildConfig.DEBUG && "DEMO".equals(store.read("sensor_mode","REAL")); }
    private boolean shakeEnabled() { return "yes".equals(store.read("shake_refresh","no")); }
    private boolean automaticTheme() { return "Otomatis dari sensor".equals(store.read("theme","Sistem")); }

    private void subscriptions() {
        if (!sensorForeground || sensors==null || snapshot.user()==null) return;
        sensors.mode(sensorDemo(),store.read("light_scenario","Normal"));
        EnumSet<Type> types=EnumSet.noneOf(Type.class);
        if (screen.equals("F01") && monitoring || screen.equals("C03") || screen.equals("C04") || screen.equals("C05"))
            types=EnumSet.allOf(Type.class);
        else if (screen.matches("F0[2-5]") && monitoring) types.add(Type.values()[screen.charAt(2)-'2']);
        if (screen.equals("C02") && shakeEnabled() && !attemptDemo()) types.add(Type.ACCELEROMETER);
        if (automaticTheme()) types.add(Type.LIGHT);
        sensors.monitor(types);
    }

    private void refreshGps(boolean shaken) {
        if (!"C02".equals(screen) || updateLocationStatus==null || attemptDemo()) return;
        long now=android.os.SystemClock.elapsedRealtime();
        if (gpsRequestedAt!=0 && now-gpsRequestedAt<16_000) return;
        gpsRequestedAt=now;
        String attempt=attemptId;
        locationVisit.begin(attempt);
        long owner=snapshot.user().id;
        lastFix=null;
        locationMessage=fineLocation()?getString(R.string.location_searching):"Aktifkan izin lokasi presisi.";
        updateLocationStatus.run();
        if (shaken) message("Guncangan terdeteksi, memperbarui lokasi");
        requestFix(fix -> finishLocationFix(attempt,owner,fix),() -> finishLocationFix(attempt,owner,null));
    }

    private void finishLocationFix(String attempt,long owner,LocationFix fix) {
        if (!"C02".equals(screen) || !locationVisit.matches(attempt,attemptId)
                || snapshot.user()==null || snapshot.user().id!=owner || updateLocationStatus==null) return;
        gpsRequestedAt=0;
        lastFix=fix;
        locationMessage=fix==null?(fineLocation()?"Lokasi belum tersedia. Coba perbarui lokasi.":"Aktifkan izin lokasi presisi."):"";
        if (fix!=null && operationalMap!=null) {
            GeoPoint point=new GeoPoint(fix.latitude(),fix.longitude());
            if (validationMarker==null) validationMarker=operationalMap.marker(point,"Lokasi perangkat");
            else { validationMarker.setPosition(point); operationalMap.invalidate(); }
        }
        updateLocationStatus.run();
    }

    private void compactReadiness() {
        LinearLayout guidance=panel(color(R.color.surface));
        append(guidance,text("Kesiapan perangkat",17,color(R.color.ink),true),-2,6);
        captureGuidance=text(captureGuidanceText(),14,color(R.color.muted),false);
        append(guidance,captureGuidance,-2,0);
    }

    private String captureGuidanceText() {
        SensorController.DeviceReadiness readiness=sensors.readiness();
        ArrayList<String> tips=new ArrayList<>();
        if (sensors.state(Type.ACCELEROMETER)==State.AVAILABLE && !readiness.motionStable())
            tips.add("Pegang ponsel dengan stabil.");
        if (sensors.state(Type.LIGHT)==State.AVAILABLE && readiness.light()!=null && readiness.light().scalar()<30)
            tips.add("Cari tempat dengan pencahayaan yang cukup.");
        if (readiness.obstruction()) tips.add("Pastikan sensor jarak tidak tertutup.");
        return tips.isEmpty()?"Posisikan wajah di dalam panduan.":String.join(" ",tips);
    }

    private void readinessCards() {
        for (int i=0;i<SENSORS.length;i++) addSensor(i);
    }

    private void printSensorEvidence(Attendance item, LinearLayout container) {
        DATA.execute(() -> {
            try {
                List<OperationalRepository.HistoricalSensor> rows=repository.sensorSnapshots(item.id());
                runOnUiThread(() -> {
                    if (isDestroyed() || !container.isAttachedToWindow()) return;
                    long measured=0;
                    java.util.LinkedHashSet<String> sources=new java.util.LinkedHashSet<>();
                    String phase=item.active()?"CHECK_IN":"CHECK_OUT";
                    for (OperationalRepository.HistoricalSensor row:rows) {
                        if (!row.evidenceType().equals(phase)) continue;
                        if (row.snapshot().usable()) { measured++; sources.add(row.snapshot().source()); }
                    }
                    String result=rows.isEmpty()?"Data sensor belum direkam pada presensi ini"
                            : measured+"/4 sensor memiliki pembacaan"+(sources.isEmpty()?"":" · "+sources);
                    append(container,text(result,14,color(R.color.ink),false),-2,4);
                });
            } catch (RuntimeException ignored) { }
        });
    }

    private void displayHistoricalSensors(LinearLayout target,List<OperationalRepository.HistoricalSensor> rows) {
        if (rows.isEmpty()) {
            append(target,text("Data sensor belum direkam pada presensi ini",14,color(R.color.muted),false),-2,8); return;
        }
        String last="";
        for (OperationalRepository.HistoricalSensor row:rows) {
            SensorSnapshot sample=row.snapshot();
            if (!last.equals(row.evidenceType())) {
                last=row.evidenceType();
                append(target,text(last.equals("CHECK_IN")?"Sensor presensi masuk":"Sensor presensi keluar",15,color(R.color.ink),true),-2,6);
            }
            String value=sample.type()==Type.PROXIMITY && sample.usable()
                    ? "Pembacaan API "+sample.scalar()+" cm" : measurement(sample);
            append(target,text(SENSORS[sample.type().ordinal()]+": "+value+" · "+sample.source()
                    +" · "+date(sample.recordedAt(),"HH.mm.ss"),14,color(R.color.ink),false),-2,6);
        }
    }

    private void addSensor(int index) {
        LinearLayout box=panel(color(R.color.surface));
        append(box,text(SENSORS[index],17,color(R.color.ink),true),-2,6);
        TextView reading=text(sensorValue(index),15,color(R.color.muted),false);
        sensorReadings.put(Type.values()[index],reading);
        append(box,reading,-2,0);
    }

    private void sensorDashboard() {
        sensorSummary=text(dashboardSummary(),15,color(R.color.muted),false);
        append(body,sensorSummary,-2,12);
        for (int i=0;i<SENSORS.length;i++) {
            Type type=Type.values()[i];
            addSensor(i);
            String route="F0"+(i+2);
            action("Detail "+SENSORS[i].toLowerCase(INDONESIA),false,() -> {
                if (!sensors.capability(type).present() || sensors.state(type)==State.REGISTRATION_FAILED) {
                    unavailableType=type; go("F06");
                } else go(route);
            });
        }
        action(monitoring?"Jeda pemantauan":"Lanjutkan pemantauan",false,() -> {
            if (monitoring) {
                for (Type type:Type.values()) {
                    frozenReadings.put(type,sensorValue(type.ordinal()));
                    frozenCharts.put(type,sensors.history(type));
                }
            } else { frozenReadings.clear(); frozenCharts.clear(); }
            monitoring=!monitoring; render();
        });
    }

    private void sensorDetail() {
        int index=screen.charAt(2)-'2';
        Type type=Type.values()[index];
        com.gatel.app.providers.SensorProvider.Capability metadata=sensors.capability(type);
        addSensor(index);
        if (metadata.present()) card(metadata.name(),metadata.vendor()+" · Rentang "+metadata.range()
                +" "+type.unit+" · Resolusi "+metadata.resolution());
        chartFeed=new SensorChart.Feed(); chartType=type;
        chartFeed.update(!monitoring && frozenCharts.containsKey(type)?frozenCharts.get(type):sensors.history(type),metadata.range());
        append(body,SensorChart.create(this,type,chartFeed),dp(180),14);
        if (type==Type.ACCELEROMETER) {
            sensorSummary=text(shakeSummary(),14,color(R.color.muted),false);
            append(body,sensorSummary,-2,8);
            line("Guncangan berulang dapat memperbarui GPS dari layar validasi jika gestur diaktifkan.");
        } else if (type==Type.LIGHT) {
            line(automaticTheme()?"Tema otomatis aktif, mengikuti cahaya sekitar jika tersedia.":"Tema otomatis tidak dipilih.");
            if (sensorDemo()) action("Atur simulasi cahaya",false,() -> choose("Intensitas simulasi",
                    new String[]{"Normal","Gelap","Terang","Tidak tersedia"},i -> {
                        store.write("light_scenario",new String[]{"Normal","Gelap","Terang","Tidak tersedia"}[i]); render();
                    }));
            link("Atur tema","H03");
        } else if (type==Type.PROXIMITY) line("Indikator dekat/jauh memakai batas sensor; sebagian perangkat memakai pembacaan biner.");
        else line("Giroskop mengukur kecepatan sudut, dalam rad/s.");
    }

    private void history(boolean admin) {
        heading(admin ? "Presensi tim" : "Riwayat presensi");
        line("Cari, filter, dan buka detail sesi presensi.");
        card(admin ? "Presensi tim lapangan" : "Ringkasan presensi", snapshot.attendances().size() + " sesi tersimpan");
        EditText search = input("Cari lokasi atau pekerja", "");
        String[] statuses = {"Semua", "Tepat waktu", "Terlambat", "Sedang berlangsung", "Selesai", "Dibatalkan"};
        String[] periods = {"Hari ini", "Bulan ini", "Semua waktu"};
        Runnable[] update=new Runnable[1];
        MaterialButton[] filter=new MaterialButton[1];
        filter[0]=action(filterLabel(),false,() -> {
            LinearLayout filters=new LinearLayout(this);
            filters.setOrientation(LinearLayout.VERTICAL);
            append(filters,text("Status",16,color(R.color.ink),true),-2,6);
            android.widget.Spinner status=filterChoices(filters,statuses,historyFilter);
            append(filters,text("Periode",16,color(R.color.ink),true),-2,6);
            android.widget.Spinner period=filterChoices(filters,periods,reportPeriod);
            new MaterialAlertDialogBuilder(this).setTitle("Filter presensi").setView(filters)
                    .setNegativeButton("Batal",null).setPositiveButton("Terapkan",(dialog,which) -> {
                        historyFilter=statuses[status.getSelectedItemPosition()];
                        reportPeriod=periods[period.getSelectedItemPosition()];
                        filter[0].setText(filterLabel()); update[0].run();
                    }).show();
        });
        if (!admin) link("Statistik presensi","G03");
        link("Ekspor CSV","G04");
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setNestedScrollingEnabled(true);
        append(body,list,dp(Math.max(200,Math.min(440,getResources().getConfiguration().screenHeightDp-320))),8);
        TextView empty = text("Tidak ada catatan untuk filter ini",15,color(R.color.muted),false);
        append(body,empty,-2,8);
        ArrayList<Attendance> rows = new ArrayList<>();
        Runnable refresh = () -> {
            rows.clear();
            for (Attendance item : snapshot.attendances())
                if (included(item) && matches(item.location()+" "+item.worker()+" "+item.identifier(),value(search))) rows.add(item);
            list.setAdapter(new ArrayAdapter<Attendance>(this, android.R.layout.simple_list_item_1, rows) {
                @Override public View getView(int index, View recycled, android.view.ViewGroup parent) {
                    Attendance item = getItem(index);
                    String label=(admin?item.worker()+" · ":"")+item.location()+"\n"
                            +date(item.start(),"d MMM yyyy")+" · "+statusLabel(item)+"\n"
                            +date(item.start(),"HH.mm")+"–"+(item.end()==0?"—":date(item.end(),"HH.mm"))
                            +(item.end()==0?"":" · "+duration(item.duration()));
                    TextView row = text(label,15,color(R.color.ink),true);
                    row.setLineSpacing(dp(3),1f);
                    GradientDrawable rowBackground = new GradientDrawable();
                    rowBackground.setColor(color(R.color.surface));
                    rowBackground.setCornerRadius(dp(16));
                    rowBackground.setStroke(dp(1), color(R.color.line));
                    row.setBackground(new InsetDrawable(rowBackground,0,dp(4),0,dp(4)));
                    row.setPadding(dp(18),dp(20),dp(18),dp(20));
                    return row;
                }
            });
            list.setVisibility(rows.isEmpty()?View.GONE:View.VISIBLE);
            empty.setVisibility(rows.isEmpty()?View.VISIBLE:View.GONE);
        };
        list.setOnItemClickListener((parent,view,index,id) -> { selected=rows.get(index).id(); go(admin?"I06":"G02"); });
        update[0]=refresh;
        watch(search,refresh); refresh.run();
        if (!admin && snapshot.attendances().isEmpty()) link("Panduan memulai presensi","G05");
    }

    private String filterLabel() { return "Filter · "+historyFilter+" · "+reportPeriod; }

    private android.widget.Spinner filterChoices(LinearLayout target,String[] items,String selectedValue) {
        android.widget.Spinner spinner=new android.widget.Spinner(this);
        var adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,items);
        spinner.setAdapter(adapter);
        spinner.setSelection(Math.max(0,java.util.Arrays.asList(items).indexOf(selectedValue)));
        append(target,spinner,dp(48),6);
        return spinner;
    }

    private static String statusLabel(Attendance item) {
        return item.active() ? "Sedang berlangsung" : item.status().equals("COMPLETED") ? "Selesai" : "Dibatalkan";
    }

    private static String punctualityLabel(Attendance item) {
        return item.punctuality().equals("ON_TIME") ? "Tepat waktu"
                : item.punctuality().equals("LATE") ? "Terlambat" : "Ketepatan tidak diketahui";
    }

    private boolean included(Attendance item) {
        return periodIncludes(item.start()) && (historyFilter.equals("Semua")
                || historyFilter.equals(statusLabel(item)) || historyFilter.equals(punctualityLabel(item)));
    }

    private boolean periodIncludes(long timestamp) {
        String pattern = reportPeriod.equals("Hari ini") ? "yyyy-MM-dd" : "yyyy-MM";
        return reportPeriod.equals("Semua waktu") || date(timestamp, pattern).equals(date(System.currentTimeMillis(), pattern));
    }

    private void attendanceDetail() {
        Attendance item=attendance(selected);
        if (item==null) {line("Catatan presensi tidak tersedia.");return;}
        heading("Ringkasan presensi");
        card(item.location(),date(item.start(),"EEEE, d MMMM yyyy")+" · "+statusLabel(item));
        card("Ketepatan waktu",punctualityLabel(item));
        if ("admin".equals(role)) line(item.worker());
        line(date(item.start(),"HH.mm")+"–"+(item.end()==0?"—":date(item.end(),"HH.mm"))
                +(item.end()==0?"":" · "+duration(item.duration())));
        showStoredProvenance(item,item.active()?"CHECK_IN":"CHECK_OUT");
        LinearLayout[] proof=new LinearLayout[1], route=new LinearLayout[1], devices=new LinearLayout[1];
        proof[0]=disclosure("Bukti kehadiran",() -> loadHistoryDetail(item,proof[0],true));
        route[0]=disclosure("Perjalanan",() -> {
            GatelMap map=osm(route[0],new GeoPoint(item.latitude(),item.longitude()));
            map.marker(new GeoPoint(item.latitude(),item.longitude()),"Lokasi presensi");
            drawStoredRoute(map,item,true);
        });
        append(route[0],text(routeMetrics(item),14,color(R.color.ink),false),-2,4);
        LinearLayout activities=disclosure("Aktivitas");
        List<FieldActivity> entries=activitiesFor(item.id());
        if (entries.isEmpty()) append(activities,text("Belum ada aktivitas.",14,color(R.color.muted),false),-2,4);
        for (FieldActivity entry:entries)
        {
            append(activities,text(entry.title()+" · "+entry.category()+" · "+date(entry.created(),"HH.mm"),
                    14,color(R.color.ink),false),-2,4);
            showActivityDocumentation(activities,entry);
        }
        devices[0]=disclosure("Detail verifikasi perangkat",() -> loadHistoryDetail(item,devices[0],false));
        append(devices[0],text("Radius "+item.radius()+" m · "+item.schedule(),14,color(R.color.ink),false),-2,4);
        if ("admin".equals(role)) {
            if (item.active()) line("Presensi yang sedang berlangsung tidak dapat dihapus.");
            else dangerAction("Hapus riwayat",() -> confirm("Hapus riwayat presensi?",
                    "Presensi, aktivitas, perjalanan, dan bukti terkait akan dihapus permanen.",
                    "Hapus",() -> runData(() -> repository.deleteAttendance(item.id()),
                            () -> { root("I05"); message("Riwayat presensi dihapus"); })));
        }
    }

    private void loadHistoryDetail(Attendance item,LinearLayout target,boolean showPhotos) {
        long owner=snapshot.user().id;
        String route=screen;
        DATA.execute(() -> {
            List<AttendanceEvidence> evidence;
            List<OperationalRepository.HistoricalSensor> readings;
            ArrayList<android.graphics.Bitmap> images=new ArrayList<>();
            try {
                evidence=repository.attendanceEvidence(item.id());
                readings=showPhotos?Collections.emptyList():repository.sensorSnapshots(item.id());
                if (showPhotos) for (AttendanceEvidence entry:evidence) {
                    android.graphics.Bitmap photo=null;
                    if (entry.photoId()!=null) try {photo=photos.thumbnail(entry.photoId());}
                    catch (java.io.IOException ignored) { }
                    images.add(photo);
                }
            } catch (RuntimeException rejected) {
                for (var image:images) if (image!=null) image.recycle();
                runOnUiThread(() -> {
                    if (historyTargetCurrent(target,route,item.id(),owner))
                        append(target,text("Bukti tidak dapat dimuat.",14,color(R.color.muted),false),-2,4);
                });
                return;
            }
            runOnUiThread(() -> {
                if (!historyTargetCurrent(target,route,item.id(),owner)) {
                    for (var image:images) if (image!=null) image.recycle();
                    return;
                }
                if (evidence.isEmpty()) append(target,text("Belum ada bukti tersimpan.",14,color(R.color.muted),false),-2,4);
                for (int i=0;i<evidence.size();i++) {
                    AttendanceEvidence entry=evidence.get(i);
                    String phase="CHECK_IN".equals(entry.type())?"Presensi masuk":"Presensi keluar";
                    append(target,text(phase,17,color(R.color.ink),true),-2,6);
                    if (!showPhotos) {
                        append(target,text(provenance(entry)+" · "+entry.faceCount()+" wajah · "
                                +Math.round(entry.distance())+" m dari lokasi"
                                +(entry.accuracy()==null?"":" · akurasi ±"+Math.round(entry.accuracy())+" m"),
                                14,color(R.color.ink),false),-2,4);
                        continue;
                    }
                    if (entry.photoCapturedAt()>0) append(target,text(date(entry.photoCapturedAt(),"d MMM · HH.mm.ss"),
                            14,color(R.color.ink),false),-2,4);
                    if (images.get(i)==null) {
                        append(target,text("REAL".equals(entry.cameraSource())?"Bukti foto hilang atau tidak dapat dibaca."
                                :"Bukti foto tidak tersedia — presensi versi simulasi.",14,color(R.color.muted),false),-2,4);
                    } else {
                        android.widget.ImageView photo=new android.widget.ImageView(this);
                        photo.setContentDescription("Foto bukti "+phase);
                        photo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                        photo.setImageBitmap(images.get(i));
                        append(target,photo,dp(180),8);
                    }
                }
                if (!showPhotos) displayHistoricalSensors(target,readings);
            });
        });
    }

    private boolean historyTargetCurrent(LinearLayout target,String route,long attendanceId,long owner) {
        return !isDestroyed() && target.isAttachedToWindow() && route.equals(screen)
                && selected==attendanceId && snapshot.user()!=null && snapshot.user().id==owner;
    }

    private String provenance(AttendanceEvidence evidence) {
        return ("REAL".equals(evidence.gpsSource())?"GPS nyata":"GPS simulasi")
                +("REAL".equals(evidence.cameraSource())?" · Kamera nyata":" · Kamera simulasi")
                +("REAL".equals(evidence.faceSource())?" · Deteksi wajah ML Kit":" · Deteksi wajah simulasi");
    }

    private void showStoredProvenance(Attendance item,String type) {
        LinearLayout target=new LinearLayout(this);
        target.setOrientation(LinearLayout.VERTICAL);
        append(body,target,-2,4);
        long owner=snapshot.user().id;
        DATA.execute(() -> {
            try {
                List<AttendanceEvidence> rows=repository.attendanceEvidence(item.id());
                String warning=rows.stream().filter(row -> type.equals(row.type())).findFirst()
                        .map(row -> "DEMO".equals(row.gpsSource()) || "DEMO".equals(row.cameraSource())
                                || "DEMO".equals(row.faceSource())?"Presensi memuat bukti simulasi.":"")
                        .orElse("Detail bukti tahap ini belum tersedia.");
                runOnUiThread(() -> {
                    if (!isDestroyed() && target.isAttachedToWindow() && snapshot.user()!=null
                            && snapshot.user().id==owner && !warning.isEmpty())
                        append(target,text(warning,14,color(R.color.ink),false),-2,4);
                });
            } catch (RuntimeException ignored) { }
        });
    }

    private void exportScreen() {
        heading("Ekspor laporan");
        line("Simpan ringkasan presensi sebagai file CSV.");
        card("Format CSV", "Memuat lokasi, waktu masuk, waktu keluar, dan status.");
        action("Periode: " + reportPeriod, false, () -> choose("Rentang tanggal",
                new String[]{"Hari ini", "Bulan ini", "Semua waktu"},
                i -> { reportPeriod = new String[]{"Hari ini", "Bulan ini", "Semua waktu"}[i]; render(); }));
        action("Ekspor CSV", true, () -> confirm("Ekspor catatan presensi?", "Pilih folder untuk menyimpan file CSV.",
                "Ekspor", this::export));
        action("Batal", false, this::back);
    }

    private void export() {
        ArrayList<Attendance> rows = new ArrayList<>();
        for (Attendance item : snapshot.attendances()) if (included(item)) rows.add(item);
        String[] prepared = new String[1];
        runData(() -> {
            java.util.Map<Long,String> sensorSources=new java.util.HashMap<>();
            java.util.Map<Long,List<AttendanceEvidence>> evidence=new java.util.HashMap<>();
            for (Attendance item:rows) {
                evidence.put(item.id(),repository.attendanceEvidence(item.id()));
                java.util.LinkedHashSet<String> sources=new java.util.LinkedHashSet<>();
                int in=0, out=0;
                for (OperationalRepository.HistoricalSensor entry:repository.sensorSnapshots(item.id())) {
                    if (!entry.snapshot().usable()) continue;
                    sources.add(entry.snapshot().source());
                    if (entry.evidenceType().equals("CHECK_IN")) in++; else out++;
                }
                if (!sources.isEmpty()) sensorSources.put(item.id(),sources+" · masuk "+in+"/4 · keluar "+out+"/4");
            }
            prepared[0]=ReportCsv.export(rows,sensorSources,evidence);
        }, () -> {
            pendingCsv = prepared[0];
            pendingCsvOwner = snapshot.user().id;
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/csv")
                    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"gatel-presensi.csv");
            try { startActivityForResult(intent,90); }
            catch (android.content.ActivityNotFoundException failure) { pendingCsv=null; message("Pemilih dokumen tidak tersedia"); }
        });
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) {
            if (request == 90) pendingCsv = null;
            return;
        }
        if (request == 91 || request == 92) {
            android.net.Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException e) {
                message("Foto tidak dapat disimpan dari sumber ini");
                return;
            }
            if (request == 91) {
                selectedActivityImage = uri.toString();
                selectedActivityPhotoAddedAt = System.currentTimeMillis();
            }
            else selectedProfileImage = uri.toString();
            MaterialButton picker = body.findViewWithTag("photo_picker");
            if (picker != null) picker.setText("Ganti foto");
            if (request == 91) updateActivityPhotoStatus();
            else updateProfilePhotoPreview(uri.toString());
            return;
        }
        if (request != 90 || pendingCsv == null || pendingCsvOwner == 0) return;
        String csv = pendingCsv;
        long owner = pendingCsvOwner;
        android.net.Uri output = data.getData();
        pendingCsv = null;
        runData(() -> {
            User user = auth.restore();
            if (user == null || user.id != owner) throw new IllegalArgumentException("Sesi ekspor sudah berakhir");
            try (OutputStream stream = getContentResolver().openOutputStream(output)) {
                if (stream == null) throw new java.io.IOException("Output stream unavailable");
                stream.write(csv.getBytes(StandardCharsets.UTF_8));
            } catch (java.io.IOException | SecurityException e) {
                throw new IllegalArgumentException("Laporan gagal disimpan");
            }
        }, () -> message("Laporan CSV disimpan"));
    }

    private void imagePicker(String selectedUri, int request) {
        MaterialButton button = action(selectedUri.isEmpty() ? "Pilih foto" : "Ganti foto", false, () -> {
            Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                    .addCategory(Intent.CATEGORY_OPENABLE);
            try { startActivityForResult(picker, request); }
            catch (android.content.ActivityNotFoundException e) { message("Pemilih foto tidak tersedia"); }
        });
        button.setTag("photo_picker");
    }

    private void activityImagePicker(String selectedUri) {
        TextView status=text(selectedUri.isEmpty()?"Belum ada foto pendukung":"Foto pendukung terpilih",
                14,color(R.color.muted),false);
        status.setTag("activity_photo_status");
        append(body,status,-2,4);
        action("Ambil foto dengan kamera",false,this::captureActivityPhoto);
        MaterialButton galleryButton=action(selectedUri.isEmpty()?"Pilih foto dari galeri":"Ganti foto dari galeri",false,() -> {
            Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                    .addCategory(Intent.CATEGORY_OPENABLE);
            try { startActivityForResult(picker,91); }
            catch (android.content.ActivityNotFoundException e) { message("Pemilih foto tidak tersedia"); }
        });
        galleryButton.setTag("activity_photo_picker");
    }

    private void captureActivityPhoto() {
        File directory=new File(getFilesDir(),"activity_photos");
        File photo=null;
        try {
            if (!directory.exists() && !directory.mkdirs()) throw new IOException("Could not create photo directory");
            photo=File.createTempFile("activity-", ".jpg", directory);
            android.net.Uri uri=androidx.core.content.FileProvider.getUriForFile(
                    this,getPackageName()+".fileprovider",photo);
            pendingActivityCameraUri=uri;
            pendingActivityCameraFile=photo.getAbsolutePath();
            activityCamera.launch(uri);
        } catch (IOException | IllegalArgumentException | android.content.ActivityNotFoundException failure) {
            if (photo!=null && photo.exists() && !photo.delete())
                android.util.Log.w("GatelActivity","Could not remove unused activity photo");
            pendingActivityCameraUri=null;
            pendingActivityCameraFile=null;
            android.util.Log.e("GatelActivity","Could not capture activity photo",failure);
            message("Kamera tidak dapat dibuka");
        }
    }

    private void discardPendingActivityPhoto() {
        if (pendingActivityCameraFile!=null) {
            File photo=new File(pendingActivityCameraFile);
            if (photo.exists() && !photo.delete())
                android.util.Log.w("GatelActivity","Could not remove cancelled activity photo");
        }
        pendingActivityCameraUri=null;
        pendingActivityCameraFile=null;
    }

    private void updateActivityPhotoStatus() {
        if (ui==null) return;
        TextView status=ui.getRoot().findViewWithTag("activity_photo_status");
        if (status!=null) status.setText("Foto pendukung terpilih");
        MaterialButton picker=ui.getRoot().findViewWithTag("activity_photo_picker");
        if (picker!=null) picker.setText("Ganti foto dari galeri");
    }

    private void showProfilePhotoPreview(String uri) {
        android.widget.ImageView preview=new android.widget.ImageView(this);
        preview.setTag("profile_photo_preview");
        preview.setImageResource(R.drawable.ic_profile);
        preview.setColorFilter(color(R.color.muted));
        if (!uri.isEmpty()) {
            try {
                preview.setImageURI(android.net.Uri.parse(uri));
                if (preview.getDrawable()!=null) preview.clearColorFilter();
            }
            catch (SecurityException revoked) { line("Akses foto tidak tersedia."); }
        }
        preview.setScaleType(uri.isEmpty()?android.widget.ImageView.ScaleType.CENTER_INSIDE
                :android.widget.ImageView.ScaleType.CENTER_CROP);
        preview.setContentDescription("Pratinjau foto profil");
        android.graphics.drawable.GradientDrawable circle=new android.graphics.drawable.GradientDrawable();
        circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        circle.setColor(color(R.color.surface));
        preview.setBackground(circle);
        preview.setClipToOutline(true);
        LinearLayout frame=new LinearLayout(this);
        frame.setGravity(android.view.Gravity.CENTER);
        frame.addView(preview,new LinearLayout.LayoutParams(dp(104),dp(104)));
        append(body,frame,dp(120),4);
    }

    private void updateProfilePhotoPreview(String uri) {
        if (ui==null) return;
        android.widget.ImageView preview=ui.getRoot().findViewWithTag("profile_photo_preview");
        if (preview==null) {
            if (screen.equals("H02")) showProfilePhotoPreview(uri);
            return;
        }
        try {
            preview.setImageURI(android.net.Uri.parse(uri));
            preview.clearColorFilter();
        } catch (SecurityException revoked) { message("Akses foto tidak tersedia."); }
    }

    private void showImage(String uri, String description, int height) {
        if (uri.isEmpty()) return;
        android.widget.ImageView image = new android.widget.ImageView(this);
        try { image.setImageURI(android.net.Uri.parse(uri)); }
        catch (SecurityException revoked) { line("Akses foto tidak tersedia."); return; }
        if (image.getDrawable() == null) return;
        image.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        image.setContentDescription(description);
        append(body, image, dp(height), 12);
    }

    private void profile() {
        User user = snapshot.user();
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(20),dp(20),dp(20),dp(18));
        GradientDrawable background = new GradientDrawable();
        background.setColor(color(R.color.brand));
        background.setCornerRadius(dp(24));
        hero.setBackground(background);
        append(body,hero,-2,18);
        showProfileImage(hero,user.photo);
        append(hero,text(user.name,24,android.graphics.Color.WHITE,true),-2,4);
        append(hero,text(user.email,15,android.graphics.Color.WHITE,false),-2,4);
        append(hero,text("ID "+user.identifier+" · "+(user.role.equals("admin")?"Admin":"Pekerja"),
                13,color(R.color.accent),false),-2,14);
        dashboardPrimaryAction(hero,"Edit profil",() -> root("H02"));
        heading("Pengaturan akun");
        link("Pengaturan","H03"); link("Diagnostik perangkat","F01");
        link("Privasi dan izin","H04");
        link("Tentang GATEL","H05");
        dangerAction("Keluar",() -> go("H06"));
    }

    private void showProfileImage(LinearLayout parent,String uri) {
        if (uri.isEmpty()) return;
        android.widget.ImageView image=new android.widget.ImageView(this);
        try { image.setImageURI(android.net.Uri.parse(uri)); }
        catch (SecurityException revoked) {
            append(parent,text("Akses foto tidak tersedia.",14,color(R.color.accent),false),-2,6);
            return;
        }
        if (image.getDrawable()==null) return;
        image.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        image.setContentDescription("Foto profil");
        android.graphics.drawable.GradientDrawable circle=new android.graphics.drawable.GradientDrawable();
        circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        circle.setColor(android.graphics.Color.TRANSPARENT);
        image.setBackground(circle);
        image.setClipToOutline(true);
        LinearLayout frame=new LinearLayout(this);
        frame.setGravity(android.view.Gravity.CENTER);
        frame.addView(image,new LinearLayout.LayoutParams(dp(104),dp(104)));
        append(parent,frame,dp(120),8);
    }

    private void editProfile() {
        User user = snapshot.user();
        heading("Edit profil");
        line("Perbarui informasi akun dan foto profil.");
        String photo=selectedProfileImage == null ? user.photo : selectedProfileImage;
        showProfilePhotoPreview(photo);
        imagePicker(photo,92);
        EditText name = input("Nama lengkap",user.name);
        EditText email = input("Email",user.email);
        action("Simpan profil",true,() -> {
            String display=value(name), mail=value(email), selectedPhoto=selectedProfileImage==null?user.photo:selectedProfileImage;
            runData(() -> repository.profile(display,mail,selectedPhoto),() -> root("H01"));
        });
        action("Batal",false,this::back);
    }

    private void settings() {
        heading("Tampilan");
        String[] themes = {"Terang", "Gelap", "Sistem", "Otomatis dari sensor"};
        action("Tema: " + store.read("theme", "Sistem"), false, () -> choose("Tampilan", themes, i -> {
            store.write("theme", themes[i]); applyTheme(themes[i]); render();
        }));
        heading("Presensi dan perjalanan");
        CheckBox shakeToggle=new CheckBox(this);
        shakeToggle.setText(R.string.shake_refresh);
        shakeToggle.setChecked(shakeEnabled());
        shakeToggle.setOnCheckedChangeListener((view,enabled) -> {
            store.write("shake_refresh",enabled?"yes":"no"); subscriptions();
        });
        append(body,shakeToggle,dp(48),8);
        String[] intervals = {"5 detik", "10 detik", "30 detik"};
        line("Interval menentukan frekuensi sampel saat perjalanan direkam.");
        action("Interval pelacakan: " + store.read("interval", intervals[0]), false,
                () -> choose("Interval pelacakan", intervals, i -> {
                    Attendance open = active();
                    if (open == null) { store.write("interval", intervals[i]); render(); }
                    else {
                        int seconds = new int[]{5,10,30}[i];
                        position.stop();
                        runData(() -> repository.tracking(open.tracking(), seconds), () -> {
                            store.write("interval", intervals[i]); attachTracking(); render();
                        });
                    }
                }));
        heading("Perangkat");
        link("Diagnostik perangkat","F01");
        link("Privasi dan izin","H04");
        action("Pengaturan izin Android",false,this::appLocationSettings);
        if (BuildConfig.DEBUG) {
            LinearLayout settingsBody=body;
            body=disclosure("Pengaturan demonstrasi");
            String[] modes = {"REAL","DEMO"};
            action("Mode sensor: "+(sensorDemo()?"DEMO":"REAL"),false,() ->
                    choose("Sumber sensor",modes,i -> {
                        store.write("sensor_mode",modes[i]); frozenReadings.clear(); frozenCharts.clear();
                        capturedSensors=Collections.emptyList();
                        lightTheme=new SensorPolicies.LightThemePolicy(null); render();
                    }));
            action("Mode selfie: "+(selfieDemo()?"DEMO":"REAL"),false,() -> choose("Sumber selfie",modes,i -> {
                discardSelfie(); store.write("selfie_mode",modes[i]); render();
            }));
            action("Mode GPS: "+store.read("gps_mode","REAL"),false,() -> choose("Mode GPS untuk sesi baru",modes,i -> {
                store.write("gps_mode",modes[i]); render();
            }));
            body=settingsBody;
        }
    }

    private void applyTheme(String theme) {
        int mode=AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        if (theme.equals("Gelap")) mode=AppCompatDelegate.MODE_NIGHT_YES;
        else if (theme.equals("Terang")) mode=AppCompatDelegate.MODE_NIGHT_NO;
        else if (theme.equals("Otomatis dari sensor")) {
            String shade=store.read("auto_shade_"+(sensorDemo()?"DEMO":"REAL"),"system");
            if (shade.equals("dark")) mode=AppCompatDelegate.MODE_NIGHT_YES;
            else if (shade.equals("light")) mode=AppCompatDelegate.MODE_NIGHT_NO;
        }
        if (AppCompatDelegate.getDefaultNightMode()!=mode) AppCompatDelegate.setDefaultNightMode(mode);
    }

    private void updateAutoTheme() {
        if (!automaticTheme() || snapshot.user()==null) return;
        SensorSnapshot sample=sensors.latest(Type.LIGHT);
        State state=sensors.state(Type.LIGHT);
        if (state==State.WAITING || state==State.PAUSED) return;
        Boolean dark=lightTheme.observe(state==State.AVAILABLE && sample!=null?sample.scalar():Double.NaN,
                android.os.SystemClock.elapsedRealtimeNanos());
        Attendance open=active();
        if (busy || screen.matches("C0[2-5]") || open!=null && open.tracking().equals("running")) return;
        String shade=dark==null?"system":dark?"dark":"light";
        String key="auto_shade_"+(sensorDemo()?"DEMO":"REAL");
        if (!shade.equals(store.read(key,"system"))) { store.write(key,shade); applyTheme("Otomatis dari sensor"); }
    }

    private void admin() {
        int active=0, completed=0, late=0, enabled=0;
        for (Attendance item : snapshot.attendances()) {
            if (item.active()) active++;
            if (item.status().equals("COMPLETED")) completed++;
            if (item.punctuality().equals("LATE")) late++;
        }
        for (AttendanceLocation site : snapshot.locations()) if (site.active()) enabled++;
        long now=System.currentTimeMillis();
        append(body,text("Halo, "+snapshot.user().name,26,color(R.color.ink),true),-2,2);
        append(body,text(date(now,"EEEE, d MMMM yyyy"),14,color(R.color.muted),false),-2,18);

        LinearLayout hero=new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(20),dp(20),dp(20),dp(18));
        GradientDrawable heroBackground=new GradientDrawable();
        heroBackground.setColor(color(R.color.brand));
        heroBackground.setCornerRadius(dp(24));
        hero.setBackground(heroBackground);
        hero.setElevation(dp(2));
        append(body,hero,-2,16);
        append(hero,text("DASHBOARD ADMIN",12,color(R.color.accent),true),-2,8);
        append(hero,text("Ringkasan operasional",23,android.graphics.Color.WHITE,true),-2,4);
        append(hero,text(snapshot.workerCount()+" pekerja · "+enabled+" lokasi aktif",
                15,android.graphics.Color.WHITE,false),-2,14);
        dashboardPrimaryAction(hero,"Kelola lokasi",() -> root("I02"));

        LinearLayout firstRow=new LinearLayout(this);
        firstRow.setOrientation(LinearLayout.HORIZONTAL);
        append(body,firstRow,-2,10);
        dashboardMetric(firstRow,String.valueOf(active),"Sesi aktif","I05");
        dashboardMetric(firstRow,String.valueOf(completed),"Sesi selesai","I05");
        LinearLayout secondRow=new LinearLayout(this);
        secondRow.setOrientation(LinearLayout.HORIZONTAL);
        append(body,secondRow,-2,18);
        dashboardMetric(secondRow,String.valueOf(late),"Terlambat","I05");
        dashboardMetric(secondRow,String.valueOf(enabled),"Lokasi aktif","I02");

        heading("Presensi terbaru");
        ArrayList<Attendance> recent=new ArrayList<>(snapshot.attendances());
        recent.sort((first,second) -> Long.compare(second.start(),first.start()));
        if (recent.isEmpty()) {
            card("Belum ada presensi","Catatan tim akan muncul di sini setelah presensi dibuat.");
        } else {
            for (int i=0;i<Math.min(3,recent.size());i++) {
                Attendance item=recent.get(i);
                listAction(body,item.id(),item.worker()+"\n"+item.location()+" · "+date(item.start(),"d MMM, HH.mm")
                        +" · "+statusLabel(item),"I06");
            }
        }
        action("Lihat semua presensi",false,() -> root("I05"));
    }

    private void locationForm() {
        boolean edit = screen.equals("I04");
        AttendanceLocation item = edit ? site(selected) : null;
        if (edit && item == null) { line("Lokasi tidak tersedia."); return; }
        heading(edit ? "Edit lokasi" : "Tambah lokasi");
        line("Atur titik peta, radius, jadwal, dan status lokasi presensi.");
        EditText name = input("Nama lokasi",edit?item.name():"");
        EditText address = input("Alamat",edit?item.address():"");
        GatelMap map=osm(edit?new GeoPoint(item.latitude(),item.longitude()):new GeoPoint(-7.2813,112.7946));
        EditText latitude=input("Lintang",edit?Double.toString(item.latitude()):"-7.2813");
        EditText longitude=input("Bujur",edit?Double.toString(item.longitude()):"112.7946");
        CheckBox coordinatesConfirmed = new CheckBox(this);
        coordinatesConfirmed.setText("Saya konfirmasi koordinat lokasi untuk presensi nyata");
        coordinatesConfirmed.setChecked(edit && item.confirmed());
        line(edit && item.sample() && !item.confirmed() ? "Lokasi contoh" : edit && item.confirmed()
                ? "Koordinat dikonfirmasi admin" : "Koordinat belum dikonfirmasi");
        java.util.function.Consumer<GeoPoint> selectPoint = point -> {
            latitude.setText(Double.toString(point.getLatitude()));
            longitude.setText(Double.toString(point.getLongitude()));
        };
        map.select(edit?new GeoPoint(item.latitude(),item.longitude()):new GeoPoint(-7.2813,112.7946),
                edit?item.radius():100,selectPoint);
        Runnable refreshPoint = () -> {
            coordinatesConfirmed.setChecked(false);
            try {
                double lat=Double.parseDouble(value(latitude)), lon=Double.parseDouble(value(longitude));
                if (GeofenceValidator.coordinates(lat,lon)) map.position(new GeoPoint(lat,lon));
            } catch (NumberFormatException ignored) { }
        };
        watch(latitude,refreshPoint); watch(longitude,refreshPoint);
        action("Gunakan lokasi perangkat",false,() -> requestFix(fix -> {
            if (GeofenceValidator.quality(fix,android.os.SystemClock.elapsedRealtimeNanos()) != GeofenceValidator.Status.INSIDE) {
                message("Ambil lokasi dengan akurasi lebih baik."); return;
            }
            GeoPoint point=new GeoPoint(fix.latitude(),fix.longitude());
            selectPoint.accept(point); map.center(point);
        },() -> message("Lokasi perangkat belum tersedia.")));
        append(body,coordinatesConfirmed,-2,8);
        EditText arrival=input("Jadwal masuk",edit?item.arrival():"07:30");
        EditText departure=input("Jadwal pulang",edit?item.departure():"17:00");
        EditText tolerance=input("Toleransi terlambat (menit)",edit?Integer.toString(item.tolerance()):"10",InputType.TYPE_CLASS_NUMBER);
        android.widget.SeekBar radius = new android.widget.SeekBar(this);
        radius.setMax(480); radius.setProgress(edit?item.radius()-20:80);
        TextView label=text("Radius "+(radius.getProgress()+20)+" m",15,color(R.color.ink),true);
        append(body,label,-2,0); append(body,radius,dp(48),8);
        radius.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar bar,int progress,boolean user) {label.setText("Radius "+(progress+20)+" m"); map.radius(progress+20);}
            @Override public void onStartTrackingTouch(android.widget.SeekBar bar) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar bar) { }
        });
        CheckBox enabled=new CheckBox(this); enabled.setText("Lokasi aktif"); enabled.setChecked(!edit||item.active());
        append(body,enabled,dp(48),8);
        action("Simpan lokasi",true,() -> {
            AttendanceLocation updated;
            try {
                updated=new AttendanceLocation(edit?item.id():-1,value(name),value(address),Double.parseDouble(value(latitude)),
                        Double.parseDouble(value(longitude)),radius.getProgress()+20,value(arrival),value(departure),
                        Integer.parseInt(value(tolerance)),enabled.isChecked(),edit&&item.sample(),coordinatesConfirmed.isChecked());
            } catch (NumberFormatException invalid) { message("Periksa koordinat dan toleransi"); return; }
            runData(() -> repository.saveLocation(updated),() -> { root("I02"); message("Lokasi disimpan"); });
        });
        if (edit && item.active()) action("Arsipkan lokasi",false,() -> confirm("Arsipkan lokasi?","Riwayat presensi tetap tersedia.","Arsipkan",() ->
                runData(() -> repository.saveLocation(new AttendanceLocation(item.id(),item.name(),item.address(),item.latitude(),
                        item.longitude(),item.radius(),item.arrival(),item.departure(),item.tolerance(),false,item.sample(),item.confirmed())),
                        () -> { root("I02"); message("Lokasi diarsipkan"); })));
        action("Batal",false,this::back);
    }

    private static String date(long time, String pattern) {
        SimpleDateFormat formatter = new SimpleDateFormat(pattern, INDONESIA);
        formatter.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Jakarta"));
        return formatter.format(new Date(time));
    }
    private static String duration(long seconds) {
        return String.format(INDONESIA, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }
}

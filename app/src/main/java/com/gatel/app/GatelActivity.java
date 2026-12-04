package com.gatel.app;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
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
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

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
    private String selectedProfileImage;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            for (TextView view : live) {
                String tag = String.valueOf(view.getTag());
                int index = tag.startsWith("sensor") ? Integer.parseInt(tag.substring(6)) : -1;
                view.setText(index < 0 ? sessionText() : sensorValue(index));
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
                    else if (visible) message("Lokasi presisi diperlukan. Periksa izin di Pengaturan Android.");
                });
        auth = new AuthService(this, store);
        repository = new SQLiteOperations(this, auth);
        photos = new AttendancePhotoStore(this);
        cameraController = new CameraController(this,this,photos);
        cameraPermission=registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
                granted -> { if (screen.equals("C04") && !isFinishing()) render(); });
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
            selectedProfileImage = state.getString("profileImage");
        }
        ui = ActivityMainBinding.inflate(getLayoutInflater());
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
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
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
        state.putString("profileImage", selectedProfileImage);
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
        if (next.equals("E02") || next.equals("E04")) selectedActivityImage = null;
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
        return lastCompleted() != null ? "B03" : "B01";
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

    private void line(String value) { append(body, text(value, 15, color(R.color.muted), false), -2, 12); }
    private void heading(String value) { append(body, text(value, 20, color(R.color.ink), true), -2, 10); }

    private LinearLayout panel(int fill) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable background = new GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(dp(16));
        append(body, box, -2, 12);
        box.setBackground(background);
        return box;
    }

    private void card(String title, String info) {
        LinearLayout box = panel(color(R.color.surface));
        append(box, text(title, 17, color(R.color.ink), true), -2, 4);
        append(box, text(info, 14, color(R.color.muted), false), -2, 0);
    }

    private FieldGraphic graphic(String kind) {
        FieldGraphic graphic = new FieldGraphic(this, kind);
        append(body, graphic, dp(196), 14);
        return graphic;
    }

    private MaterialButton action(String label, boolean primary, Runnable click) {
        MaterialButton button = new MaterialButton(this, null,
                primary ? com.google.android.material.R.attr.materialButtonStyle
                        : com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setText(label);
        button.setAllCaps(false);
        button.setMinHeight(getResources().getDimensionPixelSize(R.dimen.touch_target));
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
        append(body, button, -2, 6);
        return button;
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
                : new String[]{home(), "D01", "F01", "G01", "H01"};
        String[] labels = role.equals("admin")
                ? new String[]{"Dasbor", "Lokasi", "Presensi", "Profil"}
                : new String[]{"Beranda", "Peta", "Sensor", "Riwayat", "Profil"};
        int[] icons = {R.drawable.ic_home, R.drawable.ic_map, R.drawable.ic_sensor,
                R.drawable.ic_history, R.drawable.ic_profile};
        ui.navigation.getMenu().clear();
        int active = -1;
        for (int i = 0; i < targets.length; i++) {
            ui.navigation.getMenu().add(0, 100 + i, i, labels[i]).setIcon(
                    role.equals("admin") && i == 3 ? R.drawable.ic_profile : icons[i]);
            if (targets[i].equals(screen)) active = i;
        }
        ui.navigation.setVisibility(active < 0 ? View.GONE : View.VISIBLE);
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
        TextView title = text(titles.get(screen), 24, 0xffffffff, true);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        if (screen.equals("B01") || screen.equals("B02") || screen.equals("B03")) {
            android.widget.ImageButton notifications = new android.widget.ImageButton(this);
            notifications.setImageResource(R.drawable.ic_notifications);
            notifications.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            notifications.setContentDescription("Notifikasi");
            notifications.setOnClickListener(v -> go("B04"));
            bar.addView(notifications, dp(48), dp(48));
        }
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
                action("Buka Beranda", true, () -> root(home())); break;
            case "B01": case "B02": case "B03": dashboard(); break;
            case "B04":
                if (store.read("notification", "unread").equals("cleared")) {
                    heading("Belum ada notifikasi");
                    line("Pembaruan jadwal dan lokasi presensi akan tampil di sini.");
                } else {
                    boolean unread = store.read("notification", "unread").equals("unread");
                    card(unread ? "Lokasi baru · Belum dibaca" : "Lokasi presensi tersedia", ITS + "\nHari ini · 07.30");
                    action("Tandai sudah dibaca", false, () -> { store.write("notification", "read"); render(); });
                    action("Bersihkan notifikasi demo", false, () -> { store.write("notification", "cleared"); render(); });
                }
                break;
            case "C01": selectLocation(); break;
            case "C02": validateLocation(); break;
            case "C03":
                readinessCards();
                line(getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_ANY)
                        ?"Kamera diperlukan untuk menyimpan foto presensi privat."
                        :"Kamera perangkat tidak terdeteksi.");
                line("Pegang ponsel dengan stabil dan cari cahaya yang cukup. Sensor opsional memberi panduan perangkat.");
                action("Buka kamera", true, () -> go("C04")); break;
            case "C04": camera(); break;
            case "C05": preview(); break;
            case "C06": case "C08": success(); break;
            case "C07":
                card("Sesi aktif", sessionText());
                if (active() == null) { line("Tidak ada sesi aktif."); break; }
                card("Aktivitas tercatat", activitiesFor(active().id()).size() + " aktivitas");
                action("Lanjutkan check-out", true, () -> confirm("Akhiri sesi?", "Lokasi dan selfie akan diperiksa kembali.",
                        "Lanjutkan", () -> { Attendance open = active(); if (open != null) {
                            resetAttempt(true, open.locationId(), open.id()); go("C02");
                        } }));
                break;
            case "D01": case "D02": case "D03": case "D04": maps(); break;
            case "E01": records("activity", "E03", "Tambah aktivitas", "E02"); break;
            case "E02": case "E04": activityForm(); break;
            case "E03": detail("activity", "E04", "E05"); break;
            case "E05":
                deleteScreen("activity", "E01", "Aktivitas dan keterangannya akan dihapus."); break;
            case "F01": sensorDashboard(); break;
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
                link("Ekspor laporan", "G04"); break;
            case "G04": exportScreen(); break;
            case "G05": graphic("grafik"); heading("Presensi akan muncul di sini"); line("Selesaikan check-in dan check-out untuk mencatat kehadiran.");
                action("Buka Beranda", true, () -> root(home())); break;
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
                action("Keluar", true, () -> {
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
        int index = screen.charAt(2) - '2';
        String[] descriptions = {"Pastikan presensi tercatat di lokasi penugasan, dengan radius yang jelas.",
                "Posisikan wajah di dalam panduan kamera untuk membuat bukti presensi.",
                "Lihat perjalanan kampus dan dokumentasikan setiap kegiatan lapangan."};
        graphic(index == 1 ? "face" : index == 2 ? "rute" : "peta");
        line(descriptions[index]);
        line("Langkah " + (index + 1) + " dari 3");
        action(index == 2 ? "Mulai sekarang" : "Lanjut", true,
                () -> { if (index == 2) finishIntro(); else go(index == 0 ? "A03" : "A04"); });
        action("Lewati", false, this::finishIntro);
    }

    private void finishIntro() { store.write("intro", "yes"); root("A05"); }

    private void login() {
        if (initialAdminAvailable && role.isEmpty()) {
            initialAdminSetup();
            return;
        }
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
                    () -> root(role.equals("admin") ? "I01" : "A07"));
        });
        link("Daftar akun", "A06");
    }

    private void initialAdminSetup() {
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
    }

    private void register() {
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
        action("Kembali ke masuk", false, this::back);
    }

    private void dashboard() {
        heading("Halo, " + snapshot.user().name);
        line(date(System.currentTimeMillis(), "EEEE, d MMMM yyyy"));
        Attendance open = active(), last = lastCompleted();
        if (open != null) {
            TextView duration = text(sessionText(), 18, color(R.color.ink), true);
            duration.setTag("session"); live.add(duration);
            append(panel(color(R.color.surface)), duration, -2, 4);
            card("Lokasi presensi", open.location());
            showStoredProvenance(open,"CHECK_IN");
            link("Tambah aktivitas", "E02"); link("Lihat perjalanan", tracker());
            action("Check-out", true, () -> go("C07"));
        } else if (last != null) {
            card("Kehadiran selesai", "Check-out pukul " + date(last.end(), "HH.mm"));
            showStoredProvenance(last,"CHECK_OUT");
            action("Lihat detail presensi", true, () -> { selected = last.id(); go("G02"); });
            action("Mulai presensi baru", false, this::startFlow);
        } else {
            LinearLayout status = panel(color(R.color.brand));
            append(status, text("Lokasi penugasan", 14, color(R.color.accent), true), -2, 8);
            append(status, text(snapshot.locations().isEmpty() ? "Belum ada lokasi aktif" : snapshot.locations().get(0).name(),
                    23, 0xffffffff, true), -2, 8);
            action("Check-in", true, this::startFlow);
        }
        statistics("Ringkasan bulan ini", "yyyy-MM");
        statistics("Kehadiran mingguan", "YYYY-ww");
        heading("Aktivitas terkini");
        for (int i = 0; i < Math.min(3, snapshot.activities().size()); i++) {
            FieldActivity item = snapshot.activities().get(i);
            action(item.title(), false, () -> { selected = item.id(); go("E03"); });
        }
        link("Buka aktivitas lapangan", "E01");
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

    private void startFlow() { resetAttempt(false, -1, -1); go("C01"); }

    private void resetAttempt(boolean checkout, long siteId, long expected) {
        this.checkout = checkout;
        locationId = siteId;
        expectedAttendance = expected;
        gps = face = 0;
        discardSelfie();
        attemptFix = null;
        lastFix = null;
        locationMessage = "";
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
        EditText search = input("Cari lokasi ITS", "");
        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        append(body, results, -2, 0);
        Runnable refresh = () -> {
            results.removeAllViews();
            for (AttendanceLocation item : snapshot.locations()) {
                if (!matches(item.name(), value(search)) || !demoMode() && !item.confirmed()) continue;
                MaterialButton button = new MaterialButton(this);
                button.setText(item.name() + "\n" + item.address() + " · " + item.arrival() + "–" + item.departure());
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
        Attendance open = active();
        AttendanceLocation selected = site(locationId);
        if ((!checkout && selected == null) || (checkout && open == null)) { line("Pilih lokasi presensi kembali."); return; }
        if (!BuildConfig.DEBUG && checkout && open.source().equals("DEMO")) {
            line("Sesi lama memakai GPS simulasi. Selesaikan sesi tersebut di build demonstrasi."); return;
        }
        int radius = attemptRadius();
        String name = checkout ? open.location() : selected.name();
        String schedule = checkout ? open.schedule() : selected.arrival() + "–" + selected.departure();
        double lat = checkout ? open.latitude() : selected.latitude();
        double lon = checkout ? open.longitude() : selected.longitude();
        GeoPoint coordinate = new GeoPoint(lat,lon);
        GatelMap map = osm(coordinate);
        map.geofence(coordinate,radius); map.marker(coordinate,name);
        if (lastFix != null) map.marker(new GeoPoint(lastFix.latitude(),lastFix.longitude()),"Lokasi perangkat");
        boolean demo = attemptDemo();
        card(name, (demo ? "GPS simulasi" : "GPS nyata") + " · Radius " + radius + " m · " + schedule);
        boolean eligible;
        if (demo) {
            DemoVerification.LocationResult result = DemoVerification.LOCATION.read(radius,gps);
            card(GPS[gps],Math.round(result.distance())+" m · ±"+Math.round(result.accuracy())+" m");
            eligible = result.passes(radius);
            action("Skenario GPS demo",false,() -> choose("Kondisi GPS",GPS,i -> {gps=i;render();}));
        } else {
            GeofenceValidator.Result result = GeofenceValidator.evaluate(lastFix,lat,lon,radius,
                    checkout || selected.confirmed(),android.os.SystemClock.elapsedRealtimeNanos());
            if (lastFix != null) card(geofenceLabel(result.status()), (Double.isFinite(result.meters()) ? Math.round(result.meters())+" m · " : "")
                    +"akurasi ±"+Math.round(lastFix.accuracy())+" m · "+date(lastFix.time(),"HH.mm.ss"));
            if (!locationMessage.isEmpty()) line(locationMessage);
            eligible = result.accepted();
            action("Segarkan lokasi",false,() -> refreshGps(false));
            if (shakeEnabled()) line("Goyangkan perangkat untuk meminta pembaruan GPS.");
            if (!fineLocation()) {
                line("Lokasi presisi diperlukan untuk memeriksa radius presensi.");
                action("Pengaturan izin",false,this::appLocationSettings);
            }
        }
        action("Lanjutkan selfie",true,() -> {
            attemptFix = demo ? null : lastFix;
            attemptStarted = System.currentTimeMillis();
            attemptId = java.util.UUID.randomUUID().toString();
            face=0; discardSelfie();
            sensors.clear(); capturedSensors=Collections.emptyList();
            go(checkout ? "C04" : "C03");
        }).setEnabled(eligible);
    }

    private boolean demoMode() { return BuildConfig.DEBUG && store.read("gps_mode","REAL").equals("DEMO"); }
    private boolean attemptDemo() {
        Attendance open = active();
        return checkout && open != null ? open.source().equals("DEMO") : demoMode();
    }

    private GatelMap osm(GeoPoint center) {
        operationalMap = new GatelMap(this,center);
        append(body,operationalMap,dp(280),12);
        return operationalMap;
    }

    private static String geofenceLabel(GeofenceValidator.Status status) {
        switch (status) {
            case INSIDE: return "Dalam radius";
            case OUTSIDE: return "Di luar radius";
            case UNCERTAIN_BOUNDARY: return "Posisi dekat batas, ambil lokasi lagi";
            case LOW_ACCURACY: return "Akurasi belum cukup";
            case STALE: return "Lokasi sudah kedaluwarsa";
            case SITE_UNVERIFIED: return "Koordinat belum dikonfirmasi admin";
            case MOCK_LOCATION: return "Lokasi tiruan ditolak di mode nyata";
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
                message("Google Play Services tidak tersedia."); return;
            }
            android.location.LocationManager manager = (android.location.LocationManager)getSystemService(LOCATION_SERVICE);
            if (!androidx.core.location.LocationManagerCompat.isLocationEnabled(manager)) {
                message("Aktifkan lokasi perangkat.");
                startActivity(new Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)); return;
            }
            message("Mencari lokasi perangkat…");
            position.current(fix -> { if (visible && route.equals(screen)) callback.accept(fix); },
                    () -> { if (visible && route.equals(screen)) failure.run(); });
        };
        if (fineLocation()) read.run();
        else if (!store.read("gps_permission_requested","").isEmpty() &&
                !shouldShowRequestPermissionRationale(android.Manifest.permission.ACCESS_FINE_LOCATION)) {
            message("Aktifkan izin lokasi presisi di pengaturan aplikasi.");
            appLocationSettings();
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
            action("Skenario selfie demo",false,() -> choose("Kondisi kamera",FACE,i -> {face=i;render();}));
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
        if (evidence==null) { line("Bukti foto tidak tersedia."); action("Ambil ulang",true,this::back); return; }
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
        String verdict=evidence.count==1?"Satu wajah terdeteksi":evidence.count==0
                ?"Tidak ada wajah terdeteksi. Ambil ulang foto.":evidence.count>1
                ?"Lebih dari satu wajah terdeteksi. Ambil ulang foto.":"Deteksi wajah gagal. Coba kembali.";
        card(verdict,(evidence.count>=0?"Jumlah wajah "+evidence.count+" · ":"")
                +date(evidence.capturedAt,"HH.mm.ss")+" · GPS "+(attemptDemo()?"simulasi":"perangkat")
                +" · Snapshot sensor "+capturedSensors.stream().filter(SensorSnapshot::usable).count()+"/4");
        line("Deteksi memeriksa keberadaan dan jumlah wajah.");
        action("Ambil ulang",false,this::back);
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
        Attendance item = attendance(selected);
        if (item == null) { line("Presensi tidak tersedia."); return; }
        boolean completed = screen.equals("C08");
        card(completed ? "Presensi telah diselesaikan" : "Presensi telah dimulai", item.location()
                + "\n" + date(completed ? item.end() : item.start(), "HH.mm") + " WIB · "
                + (item.source().equals("REAL") ? "GPS nyata" : "GPS simulasi") );
        if (completed) {
            card("Ringkasan sesi", duration(item.duration()) + " · " + Math.round(item.distance()) + " m · "
                    + activitiesFor(item.id()).size() + " aktivitas");
            link("Lihat detail", "G02");
        } else action("Mulai pelacakan", true, () -> changeTracking("running", "D02"));
        LinearLayout sensorProof=panel(color(R.color.surface));
        printSensorEvidence(item,sensorProof);
        showStoredProvenance(item,item.active()?"CHECK_IN":"CHECK_OUT");
        action("Kembali ke Beranda", false, () -> root(home()));
    }

    private void maps() {
        Attendance open=active();
        Attendance target=screen.equals("D04")?attendance(selected):open;
        GeoPoint center=target==null?new GeoPoint(-7.2813,112.7946):new GeoPoint(target.latitude(),target.longitude());
        GatelMap map=osm(center);
        if (screen.equals("D01")) {
            for (AttendanceLocation site : snapshot.locations()) {
                if (!site.confirmed()) continue;
                GeoPoint point=new GeoPoint(site.latitude(),site.longitude());
                map.geofence(point,site.radius()); map.marker(point,site.name()+" · "+site.radius()+" m");
            }
            action("Pusatkan lokasi perangkat",false,() -> requestFix(fix -> {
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
        if (target.tracking().equals("running")) action("Jeda",true,() -> changeTracking("paused","D03"));
        else action(target.tracking().equals("paused")?"Lanjutkan":"Mulai pelacakan",true,() -> changeTracking("running","D02"));
        action("Hentikan",false,() -> confirm("Hentikan pelacakan?","Ringkasan perjalanan akan disimpan.","Hentikan",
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
        return "Check-in " + date(open.start(), "HH.mm") + " · "
                + duration(AttendancePolicy.seconds(open.start(), System.currentTimeMillis()));
    }

    private void watch(EditText field, Runnable changed) {
        field.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { changed.run(); }
            @Override public void afterTextChanged(android.text.Editable s) { }
        });
    }

    private void records(String key, String detail, String addLabel, String add) {
        boolean sites = key.equals("locations");
        EditText search = input(sites ? "Cari lokasi" : "Cari aktivitas", "");
        action(addLabel, true, () -> { selected = -1; go(add); });
        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        append(body, results, -2, 4);
        Runnable refresh = () -> {
            results.removeAllViews();
            if (sites) {
                for (AttendanceLocation item : snapshot.locations())
                    if (matches(item.name()+" "+item.address(),value(search))) listAction(results,item.id(),item.name()
                            + "\n" + item.radius() + " m · " + (item.active() ? "Aktif" : "Nonaktif"),detail);
            } else {
                for (FieldActivity item : snapshot.activities())
                    if (matches(item.title(), value(search))) listAction(results,item.id(),item.title()+"\n"+item.category(),detail);
            }
            if (results.getChildCount() == 0) append(results,text("Belum ada hasil",15,color(R.color.muted),false),-2,0);
        };
        watch(search,refresh); refresh.run();
    }

    private void listAction(LinearLayout parent, long id, String name, String target) {
        MaterialButton button = new MaterialButton(this);
        button.setText(name);
        button.setAllCaps(false);
        button.setOnClickListener(v -> { selected = id; go(target); });
        append(parent,button,-2,8);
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
        EditText title = input("Judul aktivitas", item == null ? "" : item.title());
        String[] category = {item == null ? CATEGORIES[0] : item.category()};
        MaterialButton categoryButton = action(category[0], false, () -> choose("Kategori aktivitas", CATEGORIES, i -> {
            category[0] = CATEGORIES[i]; renderCategory(category[0]);
        }));
        categoryButton.setTag("category");
        EditText notes = input("Deskripsi", item == null ? "" : item.description(), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        card("Lokasi penugasan", currentLocation());
        LocationFix[] activityFix = new LocationFix[1];
        TextView locationStatus = text("Koordinat kegiatan belum tersedia",14,color(R.color.muted),false);
        append(body,locationStatus,-2,8);
        if (!editing) action("Ambil lokasi kegiatan",false,() -> requestFix(fix -> {
            if (GeofenceValidator.quality(fix,android.os.SystemClock.elapsedRealtimeNanos()) != GeofenceValidator.Status.INSIDE) {
                activityFix[0]=null; locationStatus.setText("Lokasi belum memenuhi akurasi"); return;
            }
            activityFix[0]=fix; locationStatus.setText("GPS nyata · "+fix.latitude()+", "+fix.longitude());
        },() -> locationStatus.setText("Lokasi tidak tersedia. Aktivitas dapat disimpan tanpa koordinat.")));
        else if (item.latitude()!=null) locationStatus.setText("GPS nyata · "+item.latitude()+", "+item.longitude());
        imagePicker(selectedActivityImage == null ? (item == null ? "" : item.photo()) : selectedActivityImage, 91);
        action("Simpan aktivitas", true, () -> {
            if (!required(title) || !required(notes)) return;
            String name = value(title), description = value(notes), kind = category[0];
            String photo = selectedActivityImage == null ? (item == null ? "" : item.photo()) : selectedActivityImage;
            LocationFix captured = fineLocation() ? activityFix[0] : null;
            runData(() -> repository.saveActivity(item == null ? -1 : item.id(), name, kind, description, photo,captured),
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
        showImage(item.photo(), "Foto kegiatan", 180);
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
        long now=android.os.SystemClock.elapsedRealtime();
        if (gpsRequestedAt!=0 && now-gpsRequestedAt<16_000) return;
        gpsRequestedAt=now;
        if (shaken) message("Guncangan terdeteksi, memperbarui lokasi");
        requestFix(fix -> { lastFix=fix; locationMessage=""; render(); },() -> {
            lastFix=null; locationMessage="Lokasi belum tersedia. Periksa pengaturan lokasi atau coba di ruang terbuka."; render();
        });
    }

    private void compactReadiness() {
        LinearLayout guidance=panel(color(R.color.surface));
        append(guidance,text("Kesiapan perangkat",17,color(R.color.ink),true),-2,6);
        captureGuidance=text(captureGuidanceText(),14,color(R.color.muted),false);
        append(guidance,captureGuidance,-2,0);
    }

    private String captureGuidanceText() {
        SensorController.DeviceReadiness readiness=sensors.readiness();
        String motion=sensors.state(Type.ACCELEROMETER)!=State.AVAILABLE?"Gerak: "+sensorStateLabel(sensors.state(Type.ACCELEROMETER))
                :readiness.motionStable()?"Perangkat stabil":"Tahan perangkat tetap stabil";
        String light=sensors.state(Type.LIGHT)!=State.AVAILABLE || readiness.light()==null
                ?"Cahaya: "+sensorStateLabel(sensors.state(Type.LIGHT))
                :readiness.light().scalar()<30?"Cahaya sekitar rendah":"Cahaya sekitar "+Math.round(readiness.light().scalar())+" lux";
        String proximity=sensors.state(Type.PROXIMITY)!=State.AVAILABLE?"Jarak: "+sensorStateLabel(sensors.state(Type.PROXIMITY))
                :readiness.obstruction()?"Sensor jarak tertutup":"Sensor jarak tidak tertutup";
        String rotation=sensors.state(Type.GYROSCOPE)!=State.AVAILABLE?"Rotasi: "+sensorStateLabel(sensors.state(Type.GYROSCOPE))
                :readiness.rotationStable()?"Rotasi rendah":"Kurangi rotasi perangkat";
        return motion+" · "+rotation+"\n"+light+" · "+proximity;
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
                append(target,text(last.equals("CHECK_IN")?"Sensor check-in":"Sensor check-out",15,color(R.color.ink),true),-2,6);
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
            if (sensorDemo()) action("Skenario cahaya demo",false,() -> choose("Intensitas simulasi",
                    new String[]{"Normal","Gelap","Terang","Tidak tersedia"},i -> {
                        store.write("light_scenario",new String[]{"Normal","Gelap","Terang","Tidak tersedia"}[i]); render();
                    }));
            link("Atur tema","H03");
        } else if (type==Type.PROXIMITY) line("Indikator dekat/jauh memakai batas sensor; sebagian perangkat memakai pembacaan biner.");
        else line("Giroskop mengukur kecepatan sudut, dalam rad/s.");
    }

    private void history(boolean admin) {
        card(admin ? "Presensi tim lapangan" : "Ringkasan presensi", snapshot.attendances().size() + " sesi tersimpan");
        EditText search = input("Cari lokasi atau pekerja", "");
        String[] statuses = {"Semua", "Tepat waktu", "Terlambat", "Sedang berlangsung", "Selesai", "Dibatalkan"};
        action("Status: " + historyFilter, false, () -> choose("Status presensi", statuses,
                i -> { historyFilter = statuses[i]; render(); }));
        String[] periods = {"Hari ini", "Bulan ini", "Semua waktu"};
        action("Periode: " + reportPeriod, false, () -> choose("Periode", periods,
                i -> { reportPeriod = periods[i]; render(); }));
        if (!admin) link("Lihat laporan", "G03");
        link("Ekspor CSV", "G04");
        ListView list = new ListView(this);
        list.setDividerHeight(dp(4)); append(body,list,dp(240),8);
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
                    String label = (admin ? item.worker()+" · " : "")+item.location()+"\n"+date(item.start(),"d MMM yyyy · HH.mm")
                            +" · "+statusLabel(item)+" · "+punctualityLabel(item);
                    TextView row = text(label,15,color(R.color.ink),true);
                    row.setPadding(dp(14),dp(12),dp(14),dp(12)); row.setBackgroundColor(color(R.color.surface));
                    return row;
                }
            });
            list.setVisibility(rows.isEmpty()?View.GONE:View.VISIBLE);
            empty.setVisibility(rows.isEmpty()?View.VISIBLE:View.GONE);
        };
        list.setOnItemClickListener((parent,view,index,id) -> { selected=rows.get(index).id(); go(admin?"I06":"G02"); });
        watch(search,refresh); refresh.run();
        if (!admin && snapshot.attendances().isEmpty()) link("Panduan memulai presensi","G05");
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
        Attendance item = attendance(selected);
        if (item == null) { line("Catatan presensi tidak tersedia."); return; }
        card(statusLabel(item)+" · "+punctualityLabel(item),item.location()+"\n"+date(item.start(),"EEEE, d MMMM yyyy"));
        if ("admin".equals(role)) card(item.worker(),item.identifier());
        card("Waktu presensi", "Check-in "+date(item.start(),"HH.mm")+(item.end()==0 ? "" : " · Check-out "
                +date(item.end(),"HH.mm")+"\nDurasi "+duration(item.duration())));
        card("Bukti presensi", "Sumber "+item.source()+" · Radius "+item.radius()+" m · "+item.schedule());
        GatelMap historyMap = osm(new GeoPoint(item.latitude(),item.longitude()));
        historyMap.marker(new GeoPoint(item.latitude(),item.longitude()),"Lokasi presensi");
        drawStoredRoute(historyMap,item,true);
        LinearLayout proofs = panel(color(R.color.surface));
        DATA.execute(() -> {
            try {
                List<AttendanceEvidence> entries=repository.attendanceEvidence(item.id());
                ArrayList<android.graphics.Bitmap> thumbnails=new ArrayList<>();
                for (AttendanceEvidence evidence:entries) {
                    android.graphics.Bitmap bitmap=null;
                    if (evidence.photoId()!=null) try {bitmap=photos.thumbnail(evidence.photoId());}
                    catch (java.io.IOException ignored) { }
                    thumbnails.add(bitmap);
                }
                List<OperationalRepository.HistoricalSensor> stored=repository.sensorSnapshots(item.id());
                runOnUiThread(() -> {
                    if (historyMap != operationalMap || isDestroyed()) return;
                    for (int i=0;i<entries.size();i++) {
                        AttendanceEvidence evidence=entries.get(i);
                        append(proofs,text(evidence.type().equals("CHECK_IN")?"Bukti check-in":"Bukti check-out",17,color(R.color.ink),true),-2,8);
                        append(proofs,text(provenance(evidence)+" · "+evidence.faceCount()+" wajah · "
                                +Math.round(evidence.distance())+" m dari lokasi"+(evidence.accuracy()==null?"":" · akurasi ±"+Math.round(evidence.accuracy())+" m"),14,color(R.color.ink),false),-2,8);
                        if (evidence.photoCapturedAt()>0) append(proofs,text("Foto "+date(evidence.photoCapturedAt(),"d MMM · HH.mm.ss"),14,color(R.color.muted),false),-2,8);
                        if (thumbnails.get(i)==null) append(proofs,text("REAL".equals(evidence.cameraSource())
                                ?"Bukti foto hilang atau tidak dapat dibaca.":"Bukti foto tidak tersedia — presensi versi simulasi.",14,color(R.color.muted),false),-2,8);
                        else {
                            android.widget.ImageView photo=new android.widget.ImageView(this);
                            photo.setContentDescription("Foto bukti "+evidence.type());
                            photo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                            photo.setImageBitmap(thumbnails.get(i)); append(proofs,photo,dp(180),12);
                        }
                    }
                    displayHistoricalSensors(proofs,stored);
                });
            } catch (RuntimeException ignored) { }
        });
        card("Rekaman perjalanan", routeMetrics(item));
        for (FieldActivity entry : activitiesFor(item.id())) card(entry.title(),entry.category()+" · "+date(entry.created(),"HH.mm"));
        if (!role.equals("admin")) link("Detail perjalanan","D04");
    }

    private String provenance(AttendanceEvidence evidence) {
        return ("REAL".equals(evidence.gpsSource())?"GPS nyata":"GPS simulasi")
                +("REAL".equals(evidence.cameraSource())?" · Kamera nyata":" · Kamera simulasi")
                +("REAL".equals(evidence.faceSource())?" · Deteksi wajah ML Kit":" · Deteksi wajah simulasi");
    }

    private void showStoredProvenance(Attendance item,String type) {
        LinearLayout target=panel(color(R.color.surface));
        DATA.execute(() -> {
            try {
                List<AttendanceEvidence> rows=repository.attendanceEvidence(item.id());
                long usableSensors=repository.sensorSnapshots(item.id()).stream()
                        .filter(entry -> type.equals(entry.evidenceType()) && entry.snapshot().usable()).count();
                boolean tracked=item.points()>0 || item.tracked()>0 || !"stopped".equals(item.tracking());
                runOnUiThread(() -> {
                    if (isDestroyed() || !target.isAttachedToWindow()) return;
                    for (AttendanceEvidence row:rows) if (type.equals(row.type()))
                        append(target,text(provenance(row)+"\nSensor "+usableSensors+"/4"
                                +(tracked?" · Pelacakan "+("REAL".equals(item.trackingSource())?"nyata":"simulasi"):""),
                                14,color(R.color.ink),false),-2,4);
                });
            } catch (RuntimeException ignored) { }
        });
    }

    private void exportScreen() {
        card("Format CSV", "Memuat lokasi, waktu masuk, waktu keluar, dan status.");
        action("Periode: " + reportPeriod, false, () -> choose("Rentang tanggal",
                new String[]{"Hari ini", "Bulan ini", "Semua waktu"},
                i -> { reportPeriod = new String[]{"Hari ini", "Bulan ini", "Semua waktu"}[i]; render(); }));
        action("Simpan CSV", true, () -> confirm("Ekspor catatan presensi?", "Pilih folder untuk menyimpan file CSV.",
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
            if (request == 91) selectedActivityImage = uri.toString();
            else selectedProfileImage = uri.toString();
            MaterialButton picker = body.findViewWithTag("photo_picker");
            if (picker != null) picker.setText("Ganti foto terpilih");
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
        MaterialButton button = action(selectedUri.isEmpty() ? "Pilih foto" : "Ganti foto terpilih", false, () -> {
            Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                    .addCategory(Intent.CATEGORY_OPENABLE);
            try { startActivityForResult(picker, request); }
            catch (android.content.ActivityNotFoundException e) { message("Pemilih foto tidak tersedia"); }
        });
        button.setTag("photo_picker");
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
        showImage(user.photo,"Foto profil",112);
        card(user.name,user.email+"\nID "+user.identifier+" · "+(user.role.equals("admin")?"Admin":"Pekerja"));
        if (user.role.equals("worker")) card("Statistik",snapshot.attendances().size()+" presensi tersimpan");
        link("Edit profil","H02"); link("Pengaturan","H03"); link("Bantuan dan privasi","H04");
        link("Tentang GATEL","H05"); link("Keluar","H06");
    }

    private void editProfile() {
        User user = snapshot.user();
        EditText name = input("Nama lengkap",user.name);
        EditText email = input("Email",user.email);
        imagePicker(selectedProfileImage == null ? user.photo : selectedProfileImage,92);
        action("Simpan profil",true,() -> {
            String display=value(name), mail=value(email), photo=selectedProfileImage==null?user.photo:selectedProfileImage;
            runData(() -> repository.profile(display,mail,photo),() -> root("H01"));
        });
        action("Batal",false,this::back);
    }

    private void settings() {
        String[] themes = {"Terang", "Gelap", "Sistem", "Otomatis dari sensor"};
        action("Tema: " + store.read("theme", "Sistem"), false, () -> choose("Tampilan", themes, i -> {
            store.write("theme", themes[i]); applyTheme(themes[i]); render();
        }));
        CheckBox shakeToggle=new CheckBox(this);
        shakeToggle.setText(R.string.shake_refresh);
        shakeToggle.setChecked(shakeEnabled());
        shakeToggle.setOnCheckedChangeListener((view,enabled) -> {
            store.write("shake_refresh",enabled?"yes":"no"); subscriptions();
        });
        append(body,shakeToggle,dp(48),8);
        if (BuildConfig.DEBUG) action("Mode sensor: "+(sensorDemo()?"DEMO":"REAL"),false,() ->
                choose("Sumber sensor",new String[]{"REAL","DEMO"},i -> {
                    store.write("sensor_mode",i==0?"REAL":"DEMO"); frozenReadings.clear(); frozenCharts.clear(); capturedSensors=Collections.emptyList();
                    lightTheme=new SensorPolicies.LightThemePolicy(null); render();
                }));
        String[] intervals = {"5 detik", "10 detik", "30 detik"};
        if (BuildConfig.DEBUG) {
            String[] modes = {"REAL","DEMO"};
            action("Mode selfie: "+(selfieDemo()?"DEMO":"REAL"),false,() -> choose("Sumber selfie",modes,i -> {
                discardSelfie(); store.write("selfie_mode",modes[i]); render();
            }));
            action("Mode GPS: "+store.read("gps_mode","REAL"),false,() -> choose("Mode GPS untuk sesi baru",modes,i -> {
                store.write("gps_mode",modes[i]); render();
            }));
        }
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
        CheckBox alerts = new CheckBox(this);
        alerts.setText("Notifikasi aplikasi");
        alerts.setChecked(store.read("alerts", "yes").equals("yes"));
        alerts.setOnCheckedChangeListener((v, checked) -> store.write("alerts", checked ? "yes" : "no"));
        append(body, alerts, dp(48), 10);
        card("Bahasa", "Bahasa Indonesia");
        link("Privasi dan izin", "H04"); link("Pengaturan sensor", "F03");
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
        card("Admin lokal · Perangkat ini", snapshot.workerCount()+" pekerja · "+completed+" sesi selesai · "+active+" sesi aktif");
        card("Keterlambatan",late+" presensi terlambat");
        card("Lokasi presensi",enabled+" aktif · "+(snapshot.locations().size()-enabled)+" diarsipkan");
        link("Kelola lokasi","I02"); link("Presensi pekerja","I05");
    }

    private void locationForm() {
        boolean edit = screen.equals("I04");
        AttendanceLocation item = edit ? site(selected) : null;
        if (edit && item == null) { line("Lokasi tidak tersedia."); return; }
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
        EditText arrival=input("Jadwal check-in",edit?item.arrival():"07:30");
        EditText departure=input("Jadwal check-out",edit?item.departure():"17:00");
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

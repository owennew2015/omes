package com.omes.quicklogin;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Network;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.SslErrorHandler;
import android.webkit.ValueCallback;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashSet;
import java.util.List;
import java.util.Scanner;
import java.util.Set;
import org.json.JSONException;
import org.json.JSONObject;

/** One tap's worth of work: rejoin the Wi-Fi, sign in to it, sign in to acad, then show acad. */
public class LoginActivity extends Activity {
    private enum Stage { JOIN, WIFI_PAGE, SETTLE, ACAD, DONE, STOPPED }

    private static final int TICK = 250, SAVE = 2;
    private final Handler handler = new Handler();
    private final Set<String> trusted = new HashSet<String>();

    private Account account;
    private WebView web;
    private String pageScript;
    private PhoneWifi wifi;

    private Stage stage = Stage.STOPPED;
    private int run; // goes up with every attempt, so answers belonging to an old attempt are ignored
    private WifiJoin join;
    private SignIn signIn;
    private Arrival arrival;
    private Network network;
    private boolean cleared, checking, pageOpened, loading, scriptBusy, retryOnReturn, failed, frontPageTried;
    private long checkedAt, checkingSince, scriptSince, untrustedAt, settlingSince;
    private int loadErrors;
    private String askingAbout, untrustedCertificate;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (stage == Stage.STOPPED || stage == Stage.DONE) return;
            tick(SystemClock.elapsedRealtime());
            handler.postDelayed(this, TICK);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.login);
        try {
            account = Vault.load(this).get(getIntent().getStringExtra("id"));
        } catch (Exception e) {
            account = null;
        }
        // state != null means Android closed the app in the background; don't start a login by surprise.
        if (account == null || state != null) {
            finish();
            return;
        }
        ((TextView) findViewById(R.id.title)).setText(account.name);
        trusted.addAll(prefs(this).getStringSet("trusted", new HashSet<String>()));
        pageScript = readPageScript();
        setUpWeb();
        start();
    }

    @Override protected void onResume() {
        super.onResume();
        if (!retryOnReturn) return;
        retryOnReturn = false; // back from settings, where the person was fixing what stopped us
        start();
    }

    @Override protected void onDestroy() {
        run++;
        stage = Stage.STOPPED;
        handler.removeCallbacksAndMessages(null);
        if (wifi != null) wifi.close();
        if (web != null) web.destroy();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (stage == Stage.DONE && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    // ---- Steps ----

    private void start() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            begin(Stage.JOIN);
            return;
        }
        new AlertDialog.Builder(this)
                .setMessage(R.string.why_location)
                .setCancelable(false)
                .setNegativeButton(R.string.cancel, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) { finish(); }
                })
                .setPositiveButton(R.string.allow, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        requestPermissions(new String[] {Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
                    }
                }).show();
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            begin(Stage.JOIN);
        } else {
            mark(R.id.step_join, R.string.step_join, '!');
            problem(getString(R.string.no_permission), R.string.app_settings, appSettings());
        }
    }

    private Intent appSettings() {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()));
    }

    /** Starts from the Wi-Fi, or straight from acad when the person skips the Wi-Fi. */
    private void begin(Stage first) {
        handler.removeCallbacks(ticker);
        final int thisRun = ++run;
        cleared = false;
        askingAbout = null;
        hideMessage();
        web.stopLoading();
        web.loadUrl("about:blank");
        web.setVisibility(View.INVISIBLE);
        // Sign out whoever was signed in here before.
        web.clearCache(true);
        web.clearFormData();
        WebStorage.getInstance().deleteAllData();
        CookieManager.getInstance().removeAllCookies(new ValueCallback<Boolean>() {
            @Override public void onReceiveValue(Boolean any) { if (thisRun == run) cleared = true; }
        });
        if (wifi != null) wifi.close();
        wifi = null;
        if (first == Stage.JOIN) {
            wifi = new PhoneWifi(this);
            join = new WifiJoin(wifi, BuildInfo.SSID, account.studentId, account.password,
                    !failed && account.id.equals(prefs(this).getString("joined", null)), SystemClock.elapsedRealtime());
            mark(R.id.step_join, R.string.step_join, '>');
            mark(R.id.step_wifi, R.string.step_wifi, ' ');
            mark(R.id.step_acad, R.string.step_acad, ' ');
            stage = Stage.JOIN;
        } else {
            mark(R.id.step_join, R.string.skipped, '-');
            findViewById(R.id.step_wifi).setVisibility(View.GONE);
            openAcad();
        }
        handler.post(ticker);
    }

    private void tick(long now) {
        if (stage == Stage.JOIN) joinTick(now);
        else if (stage == Stage.WIFI_PAGE) {
            checkOnline(now);
            if (pageOpened) inspect(now);
            else if (signIn.next(now, null) == SignIn.Act.TIMEOUT) problem(getString(R.string.wifi_timeout));
        } else if (stage == Stage.SETTLE) {
            // Use the phone's normal connection, like a browser does, once the phone itself has moved to the Wi-Fi.
            // Tying the app to the Wi-Fi early made the owner's phone cut acad off (ERR_CONNECTION_ABORTED).
            if (wifi == null || wifi.isPhonesDefault(network) || now - settlingSince > 5000) {
                if (wifi != null) wifi.useForApp(null);
                openAcadHere();
            }
        } else if (stage == Stage.ACAD && cleared) {
            inspect(now);
        }
    }

    private void joinTick(long now) {
        WifiJoin.State state = join.next(now);
        Intent wifiSettings = new Intent(Settings.ACTION_WIFI_SETTINGS);
        switch (state) {
            case WORKING: return;
            case JOINED:
                rememberJoined(this, account.id);
                if (!cleared) return;
                network = wifi.network();
                if (network == null) return;
                mark(R.id.step_join, R.string.step_join, 'v');
                mark(R.id.step_wifi, R.string.step_wifi, '>');
                newPage(Stage.WIFI_PAGE, now);
                return;
            case TURN_ON_WIFI: problem(getString(R.string.turn_on_wifi), R.string.wifi_settings, wifiSettings); return;
            case TURN_ON_LOCATION:
                problem(getString(R.string.turn_on_location), R.string.location_settings, new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                return;
            case SAVE:
                rememberJoined(this, null);
                message(getString(R.string.tap_save));
                try {
                    startActivityForResult(wifi.saveQuestion(BuildInfo.SSID, join.needsLogin() ? account.studentId : null,
                            account.password), SAVE);
                } catch (ActivityNotFoundException | SecurityException e) {
                    blocked("no save screen");
                }
                return;
            case NOT_SAVED: problem(getString(R.string.not_saved)); return;
            case BLOCKED: blocked("no save"); return;
            case FORGET_BY_HAND: problem(getString(R.string.forget_by_hand), R.string.wifi_settings, wifiSettings); return;
            case NOT_FOUND: problem(getString(R.string.not_found)); return;
            case UNSUPPORTED: problem(getString(R.string.unsupported, wifi.security(BuildInfo.SSID))); return;
            case CHECK_LOGIN: problem(getString(R.string.check_login)); return;
            default: problem(getString(R.string.join_failed), R.string.wifi_settings, wifiSettings);
        }
    }

    /** The answer to the phone's own "Save this network?" question. */
    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code != SAVE || stage != Stage.JOIN) return;
        List<Integer> outcomes = data == null ? null : data.getIntegerArrayListExtra(Settings.EXTRA_WIFI_NETWORK_RESULT_LIST);
        if (result == RESULT_OK && outcomes != null && outcomes.contains(Settings.ADD_WIFI_RESULT_ADD_OR_UPDATE_FAILED)) {
            blocked("save failed");
            return;
        }
        hideMessage();
        join.answered(result == RESULT_OK, SystemClock.elapsedRealtime());
    }

    /** The phone refused every way to set up the Wi-Fi. The last line says how, for a screenshot. */
    private void blocked(String how) {
        problem(getString(R.string.blocked) + "\n\n" + wifi.details(BuildInfo.SSID) + ", " + how, R.string.app_settings, appSettings());
    }

    private void newPage(Stage next, long now) {
        stage = next;
        signIn = new SignIn(new HostPolicy(trusted), now, next == Stage.ACAD ? 15000 : 30000);
        pageOpened = checking = loading = scriptBusy = false;
        checkedAt = loadErrors = 0;
        frontPageTried = false;
        arrival = null;
        askingAbout = untrustedCertificate = null;
    }

    private void openAcad() {
        hideMessage();
        mark(R.id.step_acad, R.string.step_acad, '>');
        stage = Stage.SETTLE;
        settlingSince = SystemClock.elapsedRealtime();
    }

    /** When acad won't open in the app, the phone's own browser takes over; the person signs in there. */
    private void openBrowser(String why) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(BuildInfo.ACAD)));
            Toast.makeText(this, getString(R.string.in_browser, why), Toast.LENGTH_LONG).show();
            stage = Stage.DONE;
            finish(); // so Back in the browser returns to the list of accounts
        } catch (ActivityNotFoundException e) {
            problem(getString(R.string.page_failed, why));
        }
    }

    private void openAcadHere() {
        hideMessage();
        mark(R.id.step_acad, R.string.step_acad, '>');
        newPage(Stage.ACAD, SystemClock.elapsedRealtime());
        web.stopLoading();
        web.loadUrl("about:blank");
    }

    /** Asks for a tiny page that answers 204 on the real internet; a sign-in page answers anything else. */
    private void checkOnline(long now) {
        if (checking && now - checkingSince < 15000 || now - checkedAt < 700) return;
        checking = true;
        checkingSince = now;
        final int thisRun = run;
        final Network over = network;
        new Thread() {
            @Override public void run() {
                int code = 0;
                try {
                    HttpURLConnection c = (HttpURLConnection) over.openConnection(new URL(BuildInfo.CHECK));
                    c.setInstanceFollowRedirects(false);
                    c.setUseCaches(false);
                    c.setConnectTimeout(5000);
                    c.setReadTimeout(5000);
                    try { code = c.getResponseCode(); } finally { c.disconnect(); }
                } catch (IOException e) {
                    // not reachable yet; the next check tries again
                }
                final int answer = code;
                handler.post(new Runnable() {
                    @Override public void run() { if (thisRun == LoginActivity.this.run) online(answer); }
                });
            }
        }.start();
    }

    private void online(int code) {
        checking = false;
        checkedAt = SystemClock.elapsedRealtime();
        if (stage != Stage.WIFI_PAGE || code == 0) return;
        if (code == 204) {
            wifi.signedIn(network);
            mark(R.id.step_wifi, pageOpened ? R.string.step_wifi : R.string.already, 'v');
            openAcad();
        } else if (!pageOpened) {
            pageOpened = true;
            web.setVisibility(View.VISIBLE);
            wifi.useForApp(network); // the phone avoids a Wi-Fi without internet, but its sign-in page is only there
            web.loadUrl(BuildInfo.CHECK); // the Wi-Fi redirects this to its own sign-in page
        }
    }

    // ---- The web page ----

    private void inspect(final long now) {
        if (scriptBusy && now - scriptSince < 5000) return;
        if (web.getVisibility() != View.VISIBLE) web.setVisibility(View.VISIBLE);
        final Stage asked = stage;
        script(now, args("inspect", null), new ValueCallback<String>() {
            @Override public void onReceiveValue(String answer) {
                if (stage == asked) decide(SystemClock.elapsedRealtime(), Page.parse(answer));
            }
        });
    }

    private void decide(long now, Page page) {
        if (stage == Stage.ACAD && !pageOpened) {
            // openAcadHere() blanked the page. Wait until that has really happened, so nothing below can
            // act on the Wi-Fi page we just left.
            if (page != null && "null".equals(page.origin)) {
                pageOpened = true;
                arrival = new Arrival(BuildInfo.ACAD_ORIGIN);
                web.loadUrl(BuildInfo.ACAD);
            }
            return;
        }
        if (stage == Stage.ACAD && arrival.look(page, loading)) {
            finished();
            return;
        }
        if (page != null && page.login) untrustedCertificate = null; // it was only some small part of the page
        if (untrustedCertificate != null && now - untrustedAt > 8000) {
            problem(getString(R.string.bad_certificate, untrustedCertificate));
            return;
        }
        SignIn.Act act = signIn.next(now, page);
        if (act != SignIn.Act.ASK && askingAbout != null) {
            askingAbout = null;
            hideMessage();
        }
        switch (act) {
            case FILL:
                script(now, args("fill", page.origin), new ValueCallback<String>() {
                    @Override public void onReceiveValue(String ok) {
                        if ("true".equals(ok)) signIn.filled(SystemClock.elapsedRealtime());
                    }
                });
                return;
            case PRESS:
                signIn.pressed(now); // counted before pressing, so it can never be pressed twice
                script(now, args("press", page.origin), null);
                return;
            case ASK: askAbout(page.origin); return;
            case REJECTED: problem(getString(R.string.rejected, page == null ? "" : page.error)); return;
            case NEEDS_PERSON: message(getString(R.string.needs_person)); return;
            case TIMEOUT:
                if (stage == Stage.ACAD) openBrowser(web.getProgress() + "%");
                else problem(getString(R.string.wifi_timeout));
                return;
            default:
        }
    }

    private void finished() {
        stage = Stage.DONE;
        mark(R.id.step_acad, R.string.step_acad, 'v');
        findViewById(R.id.panel).setVisibility(View.GONE);
    }

    private JSONObject args(String what, String origin) {
        try {
            JSONObject o = new JSONObject().put("do", what);
            if (origin != null) o.put("origin", origin);
            if (what.equals("fill")) {
                o.put("user", account.studentId);
                o.put("pass", stage == Stage.ACAD ? account.acadPassword() : account.password);
            }
            return o;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private void script(long now, JSONObject args, final ValueCallback<String> then) {
        scriptBusy = true;
        scriptSince = now;
        final int thisRun = run;
        String safe = args.toString().replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
        web.evaluateJavascript(pageScript + "(" + safe + ")", new ValueCallback<String>() {
            @Override public void onReceiveValue(String answer) {
                if (thisRun != run) return;
                scriptBusy = false;
                if (then != null) then.onReceiveValue(answer);
            }
        });
    }

    private String readPageScript() {
        try {
            InputStream in = getAssets().open("page.js");
            try { return new Scanner(in, "UTF-8").useDelimiter("\\A").next().trim(); } finally { in.close(); }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private void setUpWeb() {
        web = (WebView) findViewById(R.id.web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        web.setDownloadListener(new DownloadListener() {
            @Override public void onDownloadStart(String url, String agent, String disposition, String type, long size) {
                Toast.makeText(LoginActivity.this, R.string.no_downloads, Toast.LENGTH_LONG).show();
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap icon) {
                loading = true;
                if (arrival != null) arrival.visited(url);
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                if (arrival != null && request.isForMainFrame()) arrival.visited(request.getUrl().toString());
                return false;
            }
            @Override public void onPageFinished(WebView v, String url) { loading = false; }

            @Override public void onReceivedError(WebView v, WebResourceRequest request, WebResourceError error) {
                if (!request.isForMainFrame() || (stage != Stage.WIFI_PAGE && stage != Stage.ACAD)) return;
                if (stage == Stage.ACAD) {
                    openBrowser(String.valueOf(error.getDescription()));
                    return;
                }
                if (++loadErrors > 3) {
                    problem(getString(R.string.page_failed, error.getDescription()));
                    return;
                }
                final int thisRun = run;
                final Stage at = stage;
                handler.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (thisRun == LoginActivity.this.run && stage == at) web.loadUrl(BuildInfo.CHECK);
                    }
                }, 2000);
            }

            /**
             * acad's phone page won't show anything until a script from another company's server arrives, and stays
             * white when that server doesn't answer. The page works without it, so it gets an empty one at once.
             */
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest request) {
                if (!"as.alipayobjects.com".equals(request.getUrl().getHost())) return null;
                return new WebResourceResponse("text/javascript", "utf-8", new ByteArrayInputStream(new byte[0]));
            }

            /** If acad ever moves its go-to-login address, start from its front page, which finds the way itself. */
            @Override public void onReceivedHttpError(WebView v, WebResourceRequest request, WebResourceResponse answer) {
                if (!request.isForMainFrame() || stage != Stage.ACAD || frontPageTried) return;
                frontPageTried = true;
                web.loadUrl(BuildInfo.ACAD_ORIGIN + "/");
            }

            @Override public void onReceivedSslError(WebView v, SslErrorHandler ssl, SslError error) {
                ssl.cancel();
                untrustedCertificate = Uri.parse(error.getUrl()).getHost();
                untrustedAt = SystemClock.elapsedRealtime();
            }
        });
    }

    // ---- What the person sees ----

    private void mark(int view, int text, char state) {
        TextView t = (TextView) findViewById(view);
        String sign = state == 'v' ? "✓" : state == '>' ? "…" : state == '!' ? "✕" : state == '-' ? "–" : "○";
        t.setVisibility(View.VISIBLE);
        t.setText(sign + "  " + getString(text));
        t.setTextColor(getColor(state == '!' ? R.color.problem : state == ' ' || state == '-' ? R.color.muted : R.color.text));
    }

    private void message(String text) {
        TextView t = (TextView) findViewById(R.id.message);
        if (t.getVisibility() == View.VISIBLE && text.contentEquals(t.getText())) return;
        t.setText(text);
        t.setVisibility(View.VISIBLE);
    }

    private void hideMessage() {
        findViewById(R.id.message).setVisibility(View.GONE);
        for (int id : new int[] {R.id.first, R.id.second, R.id.third}) findViewById(id).setVisibility(View.GONE);
    }

    private void button(int view, int text, final Runnable action) {
        Button b = (Button) findViewById(view);
        b.setText(text);
        b.setVisibility(View.VISIBLE);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
    }

    private void askAbout(final String origin) {
        if (origin.equals(askingAbout)) return;
        askingAbout = origin;
        message(getString(R.string.ask_address, origin) + (origin.startsWith("https:") ? "" : getString(R.string.ask_plain)));
        button(R.id.first, R.string.use_here, new Runnable() {
            @Override public void run() {
                trusted.add(origin);
                prefs(LoginActivity.this).edit().putStringSet("trusted", new HashSet<String>(trusted)).apply();
            }
        });
        button(R.id.second, R.string.stop, new Runnable() {
            @Override public void run() { finish(); }
        });
    }

    private void problem(String text) { problem(text, 0, null); }

    /** Stops, says why, and offers what to do next. */
    private void problem(String text, int settingsLabel, final Intent settings) {
        Stage at = stage;
        stage = Stage.STOPPED;
        failed = true; // so trying again starts from the beginning
        hideMessage();
        if (at == Stage.JOIN) mark(R.id.step_join, R.string.step_join, '!');
        if (at == Stage.WIFI_PAGE) mark(R.id.step_wifi, R.string.step_wifi, '!');
        if (at == Stage.ACAD) mark(R.id.step_acad, R.string.step_acad, '!');
        String url = web.getUrl();
        if ((at == Stage.WIFI_PAGE || at == Stage.ACAD) && url != null && url.startsWith("http")) {
            Uri u = Uri.parse(url);
            text += "\n" + getString(R.string.address, u.getScheme() + "://" + u.getEncodedAuthority() + u.getPath())
                    + " (" + web.getProgress() + "%)";
        }
        message(text);
        Runnable again = new Runnable() {
            @Override public void run() { start(); }
        };
        if (settings != null) {
            button(R.id.first, settingsLabel, new Runnable() {
                @Override public void run() {
                    retryOnReturn = true;
                    try {
                        startActivity(settings);
                    } catch (ActivityNotFoundException | SecurityException e) {
                        startActivity(appSettings()); // phone makers move and lock their own settings pages
                    }
                }
            });
            button(R.id.second, R.string.again, again);
        } else {
            button(R.id.first, R.string.again, again);
        }
        if (at != Stage.ACAD) {
            button(R.id.third, R.string.without_wifi, new Runnable() {
                @Override public void run() { begin(Stage.ACAD); }
            });
        }
    }

    /** Notes which account the phone is on Student-5G with, or null when that is no longer sure. */
    static void rememberJoined(Context c, String id) { prefs(c).edit().putString("joined", id).apply(); }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("settings", MODE_PRIVATE); }
}

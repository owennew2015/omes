package com.omes.quicklogin;

import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.ScanResult;
import android.net.wifi.SupplicantState;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiEnterpriseConfig;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.net.wifi.WifiNetworkSuggestion;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.os.UserManager;
import android.provider.Settings;
import java.io.IOException;
import java.io.InputStream;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;

/** The real phone's Wi-Fi. These calls keep working only while the app targets Android 9 or lower. */
@SuppressWarnings("deprecation")
final class PhoneWifi implements Wifi {
    private final Context context;
    private final WifiManager wifi;
    private final ConnectivityManager connectivity;
    private volatile Network network;
    private volatile int connections;

    private final ConnectivityManager.NetworkCallback watcher = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network n) { network = n; connections++; }
        @Override public void onLost(Network n) {
            if (!n.equals(network)) return;
            network = null;
            useForApp(null); // fall back to mobile data instead of a dead connection
        }
    };

    PhoneWifi(Context context) {
        this.context = context.getApplicationContext();
        wifi = (WifiManager) this.context.getSystemService(Context.WIFI_SERVICE);
        connectivity = (ConnectivityManager) this.context.getSystemService(Context.CONNECTIVITY_SERVICE);
        connectivity.registerNetworkCallback(
                new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), watcher);
        wifi.startScan();
    }

    void close() {
        connectivity.unregisterNetworkCallback(watcher);
        useForApp(null);
    }

    Network network() { return network; }

    /** Sends the app's own traffic, web pages included, over this network; null means the phone's default. */
    void useForApp(Network n) { connectivity.bindProcessToNetwork(n); }

    /** Whether other apps, such as the browser, use this network by now. */
    boolean isPhonesDefault(Network n) { return n != null && n.equals(connectivity.getActiveNetwork()); }

    /** Tells Android to check the network again now that we're signed in, so other apps start using it. */
    void signedIn(Network n) { connectivity.reportNetworkConnectivity(n, true); }

    @Override public boolean locationOn() {
        if (Build.VERSION.SDK_INT >= 28) {
            return ((LocationManager) context.getSystemService(Context.LOCATION_SERVICE)).isLocationEnabled();
        }
        return Settings.Secure.getInt(context.getContentResolver(), Settings.Secure.LOCATION_MODE, 0) != 0;
    }

    @Override public boolean isOn() { return wifi.isWifiEnabled(); }
    @Override public void turnOn() { wifi.setWifiEnabled(true); }

    @Override public boolean allowed() { return mode("android:change_wifi_state") == AppOpsManager.MODE_ALLOWED; }

    /** Android's per-app switch for changing the Wi-Fi. It is on by default, but the phone or its owner can turn it off. */
    private int mode(String op) {
        try {
            return ((AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE))
                    .checkOpNoThrow(op, Process.myUid(), context.getPackageName());
        } catch (IllegalArgumentException e) {
            return AppOpsManager.MODE_ALLOWED; // an Android version without this switch
        }
    }

    /** What the phone says about changing the Wi-Fi, for a screenshot when it refuses. Holds nothing personal. */
    String details(String ssid) {
        Bundle limits = ((UserManager) context.getSystemService(Context.USER_SERVICE)).getUserRestrictions();
        return "Android " + Build.VERSION.RELEASE + ", " + Build.MANUFACTURER + ", switch " + mode("android:change_wifi_state")
                + ", Xiaomi switch " + xiaomiMode() + ", saved " + saved(ssid).size()
                + (limits.getBoolean("no_config_wifi") || limits.getBoolean("no_add_wifi_config") ? ", restricted" : "");
    }

    /** Xiaomi keeps a second switch of its own, number 10001, that Android's normal check may not show. */
    private String xiaomiMode() {
        try {
            return String.valueOf(AppOpsManager.class.getMethod("checkOpNoThrow", int.class, int.class, String.class)
                    .invoke(context.getSystemService(Context.APP_OPS_SERVICE), 10001, Process.myUid(), context.getPackageName()));
        } catch (Exception e) {
            return "none";
        }
    }

    @Override public List<Integer> saved(String ssid) {
        List<Integer> ids = new ArrayList<Integer>();
        List<WifiConfiguration> all = wifi.getConfiguredNetworks();
        if (all != null) for (WifiConfiguration c : all) if (quote(ssid).equals(c.SSID)) ids.add(c.networkId);
        return ids;
    }

    @Override public boolean forget(int id) { return wifi.removeNetwork(id); }

    @Override public String connectedTo() {
        WifiInfo info = wifi.getConnectionInfo();
        if (info == null || info.getSSID() == null || info.getSupplicantState() != SupplicantState.COMPLETED) return null;
        return info.getSSID().replaceAll("^\"|\"$", "");
    }

    @Override public String security(String ssid) {
        String found = null;
        List<ScanResult> seen = wifi.getScanResults();
        if (seen != null) for (ScanResult r : seen) {
            if (!ssid.equals(r.SSID)) continue;
            // An access point with logins wins over an open one with the same name, which anyone could set up.
            if (r.capabilities.contains("EAP")) return LOGIN;
            if (found == null || found.equals(OPEN)) found = r.capabilities.matches(".*(PSK|WEP|SAE).*") ? r.capabilities : OPEN;
        }
        return found;
    }

    @Override public int add(String ssid, String user, String password) {
        WifiConfiguration c = new WifiConfiguration();
        c.SSID = quote(ssid);
        if (user == null) {
            c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
        } else {
            c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_EAP);
            c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.IEEE8021X);
            c.enterpriseConfig = login(user, password);
        }
        return wifi.addNetwork(c);
    }

    /** The university's kind of Wi-Fi login, for one person. */
    private WifiEnterpriseConfig login(String user, String password) {
        WifiEnterpriseConfig e = new WifiEnterpriseConfig();
        e.setEapMethod(WifiEnterpriseConfig.Eap.PEAP);
        e.setPhase2Method(WifiEnterpriseConfig.Phase2.MSCHAPV2);
        e.setIdentity(user);
        e.setPassword(password);
        // This is what tapping "Trust" does by hand, but stricter: the login is only ever sent to a
        // network that proves it belongs to the university, never to a fake one with the same name.
        e.setCaCertificates(universityCertificates());
        e.setDomainSuffixMatch("xmu.edu.my");
        return e;
    }

    private X509Certificate[] universityCertificates() {
        try {
            InputStream in = context.getAssets().open("university-ca.pem");
            try {
                return CertificateFactory.getInstance("X.509").generateCertificates(in).toArray(new X509Certificate[0]);
            } finally {
                in.close();
            }
        } catch (IOException | CertificateException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override public void connect(int id) {
        wifi.disconnect();
        wifi.enableNetwork(id, true);
        wifi.reconnect();
    }

    @Override public boolean hasNetwork() { return network != null; }

    @Override public int connections() { return connections; }

    @Override public boolean canSave() {
        return Build.VERSION.SDK_INT >= 30
                && context.getPackageManager().resolveActivity(new Intent(Settings.ACTION_WIFI_ADD_NETWORKS), 0) != null;
    }

    /** Opens the phone's own "Save this network?" question. Saving replaces any login the
     *  phone had for it, then connects. The user is null for an open network. */
    Intent saveQuestion(String ssid, String user, String password) {
        WifiNetworkSuggestion.Builder network = new WifiNetworkSuggestion.Builder().setSsid(ssid);
        if (user != null) network.setWpa2EnterpriseConfig(login(user, password));
        ArrayList<WifiNetworkSuggestion> list = new ArrayList<WifiNetworkSuggestion>();
        list.add(network.build());
        return new Intent(Settings.ACTION_WIFI_ADD_NETWORKS).putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, list);
    }

    private static String quote(String ssid) { return "\"" + ssid + "\""; }
}

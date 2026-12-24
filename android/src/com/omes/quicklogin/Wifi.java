package com.omes.quicklogin;

import java.util.List;

/** The phone's Wi-Fi, as WifiJoin needs it. Network names are plain, without quotes. */
interface Wifi {
    String OPEN = "open", LOGIN = "login";

    boolean locationOn();
    boolean isOn();
    /** False when the phone's own settings stop this app from changing the Wi-Fi, as Xiaomi phones can. */
    boolean allowed();
    void turnOn();
    List<Integer> saved(String ssid);
    /** False when Android refuses, which it does for networks this app did not add. */
    boolean forget(int id);
    String connectedTo();
    /** OPEN, LOGIN (each person has their own ID and password), or Android's own description of anything else; null when not seen. */
    String security(String ssid);
    /** Returns the new network's id, or -1 when Android refuses. The user is null for an open network. */
    int add(String ssid, String user, String password);
    void connect(int id);
    boolean hasNetwork();
}

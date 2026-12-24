package com.omes.quicklogin;

import java.util.List;

/** The phone's Wi-Fi, as WifiJoin needs it. Network names are plain, without quotes. */
interface Wifi {
    String OPEN = "open", PASSWORD = "password";

    boolean locationOn();
    boolean isOn();
    void turnOn();
    List<Integer> saved(String ssid);
    /** False when Android refuses, which it does for networks this app did not add. */
    boolean forget(int id);
    String connectedTo();
    /** OPEN, PASSWORD (one shared by everyone), or Android's own description of anything else; null when not seen. */
    String security(String ssid);
    /** Returns the new network's id, or -1 when Android refuses. The password is null for an open network. */
    int add(String ssid, String password);
    void connect(int id);
    boolean hasNetwork();
}

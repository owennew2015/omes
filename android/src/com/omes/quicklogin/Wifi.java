package com.omes.quicklogin;

import java.util.List;

/** The phone's Wi-Fi, as WifiJoin needs it. Network names are plain, without quotes. */
interface Wifi {
    boolean locationOn();
    boolean isOn();
    void turnOn();
    List<Integer> saved(String ssid);
    /** False when Android refuses, which it does for networks this app did not add. */
    boolean forget(int id);
    String connectedTo();
    /** "open", "password" or "enterprise"; null when the network has not been seen. */
    String security(String ssid);
    /** Returns the new network's id, or -1 when Android refuses. */
    int addOpen(String ssid);
    void connect(int id);
    boolean hasNetwork();
}

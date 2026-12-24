package com.omes.quicklogin;

/** Forgets one Wi-Fi network, adds it again and joins it. Call next() a few times a second. */
final class WifiJoin {
    enum State { WORKING, JOINED, TURN_ON_WIFI, TURN_ON_LOCATION, FORGET_BY_HAND, NOT_FOUND, NOT_OPEN, FAILED }
    private enum Step { TURN_ON, FORGET, LEAVE, JOIN }

    private final Wifi wifi;
    private final String ssid;
    private Step step = Step.TURN_ON;
    private long since;
    private boolean askedOn, retried;
    private int id;

    WifiJoin(Wifi wifi, String ssid, long now) {
        this.wifi = wifi;
        this.ssid = ssid;
        this.since = now;
    }

    State next(long now) {
        switch (step) {
            case TURN_ON:
                if (!wifi.locationOn()) return State.TURN_ON_LOCATION;
                if (!wifi.isOn()) {
                    if (!askedOn) wifi.turnOn();
                    askedOn = true;
                    return now - since > 10000 ? State.TURN_ON_WIFI : State.WORKING;
                }
                go(Step.FORGET, now);
                return State.WORKING;
            case FORGET:
                if (notOpen()) return State.NOT_OPEN;
                for (int saved : wifi.saved(ssid)) if (!wifi.forget(saved)) return State.FORGET_BY_HAND;
                go(Step.LEAVE, now);
                return State.WORKING;
            case LEAVE:
                if (ssid.equals(wifi.connectedTo()) && now - since < 6000) return State.WORKING;
                if (notOpen()) return State.NOT_OPEN;
                id = wifi.addOpen(ssid);
                if (id < 0) return State.FORGET_BY_HAND;
                wifi.connect(id);
                go(Step.JOIN, now);
                return State.WORKING;
            default:
                if (ssid.equals(wifi.connectedTo()) && wifi.hasNetwork()) return State.JOINED;
                if (now - since > 30000) {
                    String security = wifi.security(ssid);
                    return security == null ? State.NOT_FOUND : notOpen() ? State.NOT_OPEN : State.FAILED;
                }
                if (now - since > 12000 && !retried && !ssid.equals(wifi.connectedTo())) {
                    retried = true;
                    wifi.connect(id);
                }
                return State.WORKING;
        }
    }

    private boolean notOpen() {
        String security = wifi.security(ssid);
        return security != null && !security.equals("open");
    }

    private void go(Step next, long now) {
        step = next;
        since = now;
    }
}
